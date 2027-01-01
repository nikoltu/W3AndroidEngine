/*
** JNI bridge of com.etheller.warsmash.lua.LuaState.
**
** Rules kept here:
**  - Lua errors never cross a Java frame: Java is only called from the C functions below, and an
**    error raised after such a call is raised once the call has returned.
**  - Everything that can run Lua code (call, tostring) is protected; the other entry points only
**    use raw accessors, so no metamethod and no error can run through them.
**  - Strings cross as byte arrays (Lua strings are bytes, JNI strings are modified UTF-8).
**  - The JNIEnv is valid only during a native call, so it is stored on entry to the functions that run Lua.
**  - Everything that can allocate (pushing a string or a closure, growing a table) runs under wc_protect, so an
**    out-of-memory error comes back as a failure result instead of unwinding through Java frames or panicking.
*/
#include <jni.h>
#include <limits.h>
#include <stdint.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>

#include "lua.h"
#include "lauxlib.h"
#include "lualib.h"

#if defined(_WIN32)
#define WC_EXPORT __declspec(dllexport)
#else
#define WC_EXPORT __attribute__((visibility("default")))
#endif
#define JFUNC(name) WC_EXPORT JNICALL Java_com_etheller_warsmash_lua_LuaState_##name

/* how many values cross without a call for each: the first arguments of a Java function */
#define PASSED 16

/* a type with four bits: the types of Lua, and the integers among the numbers */
#define PASSED_INTEGER 9

/* what dispatch returns for a result in values[0]: PLAIN_RESULT + its type as passed */
#define PLAIN_RESULT (INT_MIN + 1)

/* Java functions that only calculate, which the bridge does itself for the usual arguments; LuaState has the numbers */
#define PLAIN_INTEGER_TO_TEXT 1
#define PLAIN_INTEGER_TO_REAL 2
#define PLAIN_REAL_TO_INTEGER 3
#define PLAIN_TEXT_LENGTH 4
#define PLAIN_TEXT_PART 5
/* integers up to this are the same as a float */
#define EXACT_IN_FLOAT (1 << 24)

/* how many Java functions a coroutine can be started with the answers of */
#define ANSWERS 2

typedef struct JState {
  wc_ctx base;  /* first: the context pointer of the Lua state points here */
  lua_State *L;
  JNIEnv *env;
  jobject self;
  jmethodID dispatch;
  jmethodID random;
  jmethodID print;
  jmethodID setPending;
  int64_t mem_used;
  int64_t mem_limit;
  int64_t op_limit;  /* instructions a call or a resume from Java may run, 0 for no limit */
  int64_t op_left;
  int op_own;  /* whether a resume inside a running one has a budget of its own */
  int op_step;
  char *last_error;  /* the message of the last failed persist / unpersist */
  lua_State *answered;  /* the coroutine whose start brought the answers, NULL for none */
  int64_t answered_time;  /* values[PASSED] then */
  jint answer_functions[ANSWERS];
  int64_t answers[ANSWERS];
  unsigned char *plain;  /* for the id of a Java function which PLAIN_ it is, 0 for none */
  jint plain_count;
  /* the Java side reads and writes them through a direct buffer; the last one goes up when the answers end */
  int64_t values[PASSED + 1];
} JState;

static void *l_alloc(void *ud, void *ptr, size_t osize, size_t nsize) {
  JState *js = (JState *)ud;
  void *np;
  if (ptr == NULL) osize = 0;
  if (nsize == 0) {
    if (ptr != NULL) {
      js->mem_used -= (int64_t)osize;
      free(ptr);
    }
    return NULL;
  }
  if (js->mem_limit > 0 && nsize > osize && js->mem_used + (int64_t)(nsize - osize) > js->mem_limit)
    return NULL;
  np = realloc(ptr, nsize);
  if (np != NULL) js->mem_used += (int64_t)nsize - (int64_t)osize;
  return np;
}

static jbyteArray to_jbytes(JNIEnv *env, const char *s, size_t n) {
  jbyteArray a = (*env)->NewByteArray(env, (jsize)n);
  if (a != NULL && n > 0) (*env)->SetByteArrayRegion(env, a, 0, (jsize)n, (const jbyte *)s);
  return a;
}

/* a Java exception is pending after a call into Java: hand it to the Java side and raise a Lua error */
static int raise_java(lua_State *L, JState *js) {
  jthrowable ex = (*js->env)->ExceptionOccurred(js->env);
  (*js->env)->ExceptionClear(js->env);
  if (ex != NULL) {
    (*js->env)->CallVoidMethod(js->env, js->self, js->setPending, ex);
    (*js->env)->DeleteLocalRef(js->env, ex);
    (*js->env)->ExceptionClear(js->env);
  }
  return luaL_error(L, "exception in a Java callback");
}

/* stores a value that is no object of Lua; the result is its type as passed, also of one that is not stored */
static int pass_value(JState *js, int slot, lua_State *L, int idx) {
  int type = lua_type(L, idx);
  switch (type) {
    case LUA_TBOOLEAN:
      js->values[slot] = lua_toboolean(L, idx);
      break;
    case LUA_TNUMBER:
      if (lua_isinteger(L, idx)) {
        js->values[slot] = (int64_t)lua_tointeger(L, idx);
        type = PASSED_INTEGER;
      }
      else {
        double number = (double)lua_tonumber(L, idx);
        memcpy(&js->values[slot], &number, sizeof(number));
      }
      break;
    case LUA_TLIGHTUSERDATA:
      js->values[slot] = (int64_t)(intptr_t)lua_touserdata(L, idx);
      break;
    default:
      break;
  }
  return type;
}

static void push_passed(JState *js, lua_State *L, int type) {
  switch (type) {
    case LUA_TBOOLEAN:
      lua_pushboolean(L, js->values[0] != 0);
      break;
    case PASSED_INTEGER:
      lua_pushinteger(L, (lua_Integer)js->values[0]);
      break;
    case LUA_TNUMBER: {
      double number;
      memcpy(&number, &js->values[0], sizeof(number));
      lua_pushnumber(L, (lua_Number)number);
      break;
    }
    case LUA_TLIGHTUSERDATA:
      lua_pushlightuserdata(L, (void *)(intptr_t)js->values[0]);
      break;
    default:
      lua_pushnil(L);
      break;
  }
}

/* whether the first n bytes are ASCII, where a character of Java is a byte */
static int is_ascii(const char *s, size_t n) {
  size_t i;
  for (i = 0; i < n; i++) {
    if ((unsigned char)s[i] >= 0x80) return 0;
  }
  return 1;
}

/* the result of a function that only calculates on the stack, or 0 where the arguments are not the usual ones: Java has
   the rules and the errors for those */
static int plain_result(lua_State *L, int kind, int top) {
  size_t n;
  const char *s;
  if (top < 1) return 0;
  switch (kind) {
    case PLAIN_INTEGER_TO_TEXT: {
      char text[16];
      int length;
      if (lua_type(L, 1) != LUA_TNUMBER || !lua_isinteger(L, 1)) return 0;
      length = snprintf(text, sizeof(text), "%d", (int)(int32_t)lua_tointeger(L, 1));
      lua_pushlstring(L, text, (size_t)length);
      return 1;
    }
    case PLAIN_INTEGER_TO_REAL: {
      lua_Integer i;
      if (lua_type(L, 1) != LUA_TNUMBER || !lua_isinteger(L, 1)) return 0;
      i = lua_tointeger(L, 1);
      if (i < -EXACT_IN_FLOAT || i > EXACT_IN_FLOAT) return 0;
      lua_pushnumber(L, (lua_Number)i);
      return 1;
    }
    case PLAIN_REAL_TO_INTEGER: {
      double number;
      if (lua_type(L, 1) != LUA_TNUMBER) return 0;
      number = (double)(float)lua_tonumber(L, 1);  /* a real of the game has 32 bits */
      if (!(number >= -EXACT_IN_FLOAT && number <= EXACT_IN_FLOAT)) return 0;
      lua_pushinteger(L, (lua_Integer)number);
      return 1;
    }
    case PLAIN_TEXT_LENGTH:
      if (lua_type(L, 1) != LUA_TSTRING) return 0;
      s = lua_tolstring(L, 1, &n);
      /* a key of the map's texts stands for that text */
      if ((n > 0 && s[0] == 'T') || !is_ascii(s, n)) return 0;
      lua_pushinteger(L, (lua_Integer)n);
      return 1;
    case PLAIN_TEXT_PART: {
      lua_Integer from, to;
      if (top < 3 || lua_type(L, 1) != LUA_TSTRING || lua_type(L, 2) != LUA_TNUMBER || !lua_isinteger(L, 2)
          || lua_type(L, 3) != LUA_TNUMBER || !lua_isinteger(L, 3)) return 0;
      s = lua_tolstring(L, 1, &n);
      from = lua_tointeger(L, 2);
      to = lua_tointeger(L, 3);
      if (from < 0 || from > to || (size_t)to > n || !is_ascii(s, (size_t)to)) return 0;
      lua_pushlstring(L, s + from, (size_t)(to - from));
      return 1;
    }
    default:
      return 0;
  }
}

/* Lua function: a registered Java function; upvalue 1 is its id */
static int java_function(lua_State *L) {
  JState *js = (JState *)wc_getctx(L);
  jint id = (jint)lua_tointeger(L, lua_upvalueindex(1));
  int top = lua_gettop(L);
  uint64_t types = 0;
  jvalue arguments[4];
  jint n;
  int i;
  if (js->answered == L && js->answered_time == js->values[PASSED]) {
    for (i = 0; i < ANSWERS; i++) {
      if (js->answer_functions[i] == id) {
        lua_settop(L, 0);
        lua_pushlightuserdata(L, (void *)(intptr_t)js->answers[i]);
        return 1;
      }
    }
  }
  if (id < js->plain_count && js->plain[id] != 0 && plain_result(L, js->plain[id], top)) return 1;
  for (i = 0; i < top && i < PASSED; i++) types |= (uint64_t)pass_value(js, i, L, i + 1) << (i * 4);
  arguments[0].i = id;
  arguments[1].j = (jlong)(intptr_t)L;
  arguments[2].i = top;
  arguments[3].j = (jlong)types;
  n = (*js->env)->CallIntMethodA(js->env, js->self, js->dispatch, arguments);
  if ((*js->env)->ExceptionCheck(js->env)) return raise_java(L, js);
  if (n >= PLAIN_RESULT && n <= PLAIN_RESULT + PASSED_INTEGER) {
    lua_settop(L, 0);
    push_passed(js, L, n - PLAIN_RESULT);
    return 1;
  }
  if (n == INT_MIN) return luaL_error(L, "not enough memory");  /* no error value could be pushed */
  if (n < -1) {  /* the Java function yields -2 - n values */
    int k = -2 - n;
    if (k > lua_gettop(L)) return luaL_error(L, "bad number of yielded values");
    return lua_yield(L, k);
  }
  if (n < 0) return lua_error(L);  /* the Java side left the error value on the stack */
  return n;
}

/* count hook: the instruction budget of the running call or resume is used up */
static void count_hook(lua_State *L, lua_Debug *ar) {
  JState *js = (JState *)wc_getctx(L);
  (void)ar;
  js->op_left -= js->op_step;
  if (js->op_left <= 0) {
    lua_pushliteral(L, "operation limit");
    lua_error(L);
  }
}

static void apply_hook(JState *js, lua_State *L) {
  if (js->op_limit > 0) lua_sethook(L, count_hook, LUA_MASKCOUNT, js->op_step);
  else lua_sethook(L, NULL, 0, 0);
}

static uint64_t java_random(lua_State *L, wc_ctx *ctx) {
  JState *js = (JState *)ctx;
  jlong r = (*js->env)->CallLongMethod(js->env, js->self, js->random);
  if ((*js->env)->ExceptionCheck(js->env)) raise_java(L, js);
  return (uint64_t)r;
}

static void java_print(lua_State *L, const char *s, size_t l) {
  JState *js = (JState *)wc_getctx(L);
  jbyteArray a = to_jbytes(js->env, s, l);
  if (a == NULL) {
    (*js->env)->ExceptionClear(js->env);
    luaL_error(L, "not enough memory");
    return;
  }
  (*js->env)->CallVoidMethod(js->env, js->self, js->print, a);
  (*js->env)->DeleteLocalRef(js->env, a);
  if ((*js->env)->ExceptionCheck(js->env)) raise_java(L, js);
}

static int msgh(lua_State *L) {
  const char *msg = lua_tostring(L, 1);
  if (msg == NULL) {
    if (luaL_callmeta(L, 1, "__tostring") && lua_type(L, -1) == LUA_TSTRING)
      return 1;
    msg = lua_pushfstring(L, "(error object is a %s value)", luaL_typename(L, 1));
  }
  luaL_traceback(L, L, msg, 1);
  return 1;
}

static int tostring_helper(lua_State *L) {
  luaL_tolstring(L, 1, NULL);
  return 1;
}

static jbyteArray pop_message(JNIEnv *env, lua_State *L) {
  size_t n = 0;
  const char *m = lua_tolstring(L, -1, &n);
  jbyteArray r = m != NULL ? to_jbytes(env, m, n) : to_jbytes(env, "error", 5);
  lua_pop(L, 1);
  return r;
}

typedef struct {
  const char *s;
  size_t n;
  jlong v;
  int idx;
  int type;
} Op;

/* runs an allocating operation; on failure the stack is cut back to what it was before, minus the values the
   operation would have consumed */
static int guarded(lua_State *L, wc_pfn f, Op *op, int consumed) {
  int top = lua_gettop(L);
  if (wc_protect(L, f, op) != LUA_OK) {
    lua_settop(L, top - consumed);
    return 0;
  }
  return 1;
}

static void op_pushbytes(lua_State *L, void *ud) { Op *o = (Op *)ud; lua_pushlstring(L, o->s, o->n); }
static void op_pushfunction(lua_State *L, void *ud) { Op *o = (Op *)ud; lua_pushinteger(L, (lua_Integer)o->v); lua_pushcclosure(L, java_function, 1); }
static void op_newtable(lua_State *L, void *ud) { (void)ud; lua_newtable(L); }
static void op_getfield(lua_State *L, void *ud) { Op *o = (Op *)ud; lua_pushstring(L, o->s); o->type = lua_rawget(L, o->idx); }
static void op_setfield(lua_State *L, void *ud) { Op *o = (Op *)ud; lua_pushstring(L, o->s); lua_insert(L, -2); lua_rawset(L, o->idx); }
static void op_seti(lua_State *L, void *ud) { Op *o = (Op *)ud; lua_rawseti(L, o->idx, (lua_Integer)o->v); }
static void op_rawset(lua_State *L, void *ud) { Op *o = (Op *)ud; lua_rawset(L, o->idx); }
static void op_getglobal(lua_State *L, void *ud) {
  Op *o = (Op *)ud;
  lua_rawgeti(L, LUA_REGISTRYINDEX, LUA_RIDX_GLOBALS);
  lua_pushstring(L, o->s);
  o->type = lua_rawget(L, -2);
  lua_remove(L, -2);
}
static void op_setglobal(lua_State *L, void *ud) {
  Op *o = (Op *)ud;
  lua_rawgeti(L, LUA_REGISTRYINDEX, LUA_RIDX_GLOBALS);
  lua_pushstring(L, o->s);
  lua_pushvalue(L, -3);
  lua_rawset(L, -3);
  lua_pop(L, 2);
}
static void op_tolstring(lua_State *L, void *ud) { Op *o = (Op *)ud; o->s = lua_tolstring(L, o->idx, &o->n); }

static void op_openlibs(lua_State *L, void *ud) { (void)ud; luaL_openlibs(L); }

#define STATE(p) ((lua_State *)(intptr_t)(p))
#define JS(p) ((JState *)(intptr_t)(p))

jlong JFUNC(nNew)(JNIEnv *env, jclass cls, jobject self, jlong memLimit) {
  JState *js = (JState *)calloc(1, sizeof(JState));
  jclass k;
  (void)cls;
  if (js == NULL) return 0;
  wc_ctx_init(&js->base);
  js->base.print = java_print;
  js->mem_limit = memLimit;
  js->env = env;
  js->self = (*env)->NewGlobalRef(env, self);
  k = (*env)->GetObjectClass(env, self);
  js->dispatch = (*env)->GetMethodID(env, k, "dispatch", "(IJIJ)I");
  js->random = (*env)->GetMethodID(env, k, "randomHook", "()J");
  js->print = (*env)->GetMethodID(env, k, "printHook", "([B)V");
  js->setPending = (*env)->GetMethodID(env, k, "setPending", "(Ljava/lang/Throwable;)V");
  (*env)->DeleteLocalRef(env, k);
  if (js->self == NULL || js->dispatch == NULL || js->random == NULL || js->print == NULL || js->setPending == NULL) {
    if (js->self != NULL) (*env)->DeleteGlobalRef(env, js->self);
    free(js);
    return 0;
  }
  js->L = lua_newstate(l_alloc, js);
  if (js->L == NULL) {
    (*env)->DeleteGlobalRef(env, js->self);
    free(js);
    return 0;
  }
  *(wc_ctx **)lua_getextraspace(js->L) = &js->base;
  if (wc_protect(js->L, op_openlibs, NULL) != LUA_OK) {  /* a memory limit too small for the libraries */
    lua_close(js->L);
    (*env)->DeleteGlobalRef(env, js->self);
    free(js);
    return 0;
  }
  return (jlong)(intptr_t)js;
}

jlong JFUNC(nMain)(JNIEnv *env, jclass cls, jlong js) {
  (void)env; (void)cls;
  return (jlong)(intptr_t)JS(js)->L;
}

/* the memory of the passed values, as long as the state is open */
jobject JFUNC(nValues)(JNIEnv *env, jclass cls, jlong p) {
  (void)cls;
  return (*env)->NewDirectByteBuffer(env, JS(p)->values, (jlong)sizeof(JS(p)->values));
}

void JFUNC(nClose)(JNIEnv *env, jclass cls, jlong p) {
  JState *js = JS(p);
  (void)cls;
  js->env = env;
  lua_close(js->L);  /* no __gc runs, so no Java is called */
  (*env)->DeleteGlobalRef(env, js->self);
  free(js->last_error);
  free(js->plain);
  free(js);
}

/* from now on the Java function with this id is the given PLAIN_; false when out of memory */
jboolean JFUNC(nSetPlain)(JNIEnv *env, jclass cls, jlong p, jint id, jint plain) {
  JState *js = JS(p);
  (void)env; (void)cls;
  if (id >= js->plain_count) {
    jint count = id + 256;
    unsigned char *grown = (unsigned char *)realloc(js->plain, (size_t)count);
    if (grown == NULL) return JNI_FALSE;
    memset(grown + js->plain_count, 0, (size_t)(count - js->plain_count));
    js->plain = grown;
    js->plain_count = count;
  }
  js->plain[id] = (unsigned char)plain;
  return JNI_TRUE;
}

void JFUNC(nSetRandomHook)(JNIEnv *env, jclass cls, jlong p, jboolean on) {
  (void)env; (void)cls;
  JS(p)->base.random_hook = on ? java_random : NULL;
}

void JFUNC(nSetTime)(JNIEnv *env, jclass cls, jlong p, jlong seconds, jint zoneOffset, jdouble clock) {
  (void)env; (void)cls;
  JS(p)->base.time_seconds = (LUA_INTEGER)seconds;
  JS(p)->base.zone_offset_seconds = (LUA_INTEGER)zoneOffset;
  JS(p)->base.clock_seconds = clock;
}

jlong JFUNC(nMemoryUsed)(JNIEnv *env, jclass cls, jlong p) {
  (void)env; (void)cls;
  return (jlong)JS(p)->mem_used;
}

void JFUNC(nSetMemoryLimit)(JNIEnv *env, jclass cls, jlong p, jlong limit) {
  (void)env; (void)cls;
  JS(p)->mem_limit = limit;
}

void JFUNC(nCollect)(JNIEnv *env, jclass cls, jlong p) {
  (void)env; (void)cls;
  lua_gc(STATE(p), LUA_GCCOLLECT, 0);
}

/* returns null when the chunk was pushed, otherwise the error message */
jbyteArray JFUNC(nLoad)(JNIEnv *env, jclass cls, jlong p, jbyteArray code, jbyteArray name) {
  lua_State *L = STATE(p);
  jsize n = (*env)->GetArrayLength(env, code);
  jsize nn = (*env)->GetArrayLength(env, name);
  char *buf = (char *)malloc((size_t)n + 1);
  char *nm = (char *)malloc((size_t)nn + 1);
  int rc;
  (void)cls;
  if (buf == NULL || nm == NULL || !lua_checkstack(L, 2)) {
    free(buf);
    free(nm);
    return to_jbytes(env, "not enough memory", 17);
  }
  (*env)->GetByteArrayRegion(env, code, 0, n, (jbyte *)buf);
  (*env)->GetByteArrayRegion(env, name, 0, nn, (jbyte *)nm);
  nm[nn] = 0;
  rc = luaL_loadbufferx(L, buf, (size_t)n, nm, "t");
  free(buf);
  free(nm);
  return rc == LUA_OK ? NULL : pop_message(env, L);
}

/* calls the function below the arguments; null on success, otherwise the message with the traceback */
jbyteArray JFUNC(nCall)(JNIEnv *env, jclass cls, jlong jsp, jlong p, jint nargs, jint nresults, jboolean reset) {
  JState *js = JS(jsp);
  lua_State *L = STATE(p);
  int base = lua_gettop(L) - nargs;
  int rc;
  (void)cls;
  js->env = env;
  if (reset) js->op_left = js->op_limit;
  if (!lua_checkstack(L, 1)) return to_jbytes(env, "stack overflow", 14);
  lua_pushcfunction(L, msgh);
  lua_insert(L, base);
  rc = lua_pcall(L, nargs, nresults, base);
  lua_remove(L, base);
  return rc == LUA_OK ? NULL : pop_message(env, L);
}

/* the text of a value as tostring makes it (the error message if its __tostring failed) */
jbyteArray JFUNC(nToDisplay)(JNIEnv *env, jclass cls, jlong jsp, jlong p, jint idx) {
  JState *js = JS(jsp);
  lua_State *L = STATE(p);
  jbyteArray r;
  size_t n;
  const char *s;
  (void)cls;
  js->env = env;
  if (!lua_checkstack(L, 3)) return to_jbytes(env, "stack overflow", 14);
  idx = lua_absindex(L, idx);
  lua_pushcfunction(L, tostring_helper);
  lua_pushvalue(L, idx);
  if (lua_pcall(L, 1, 1, 0) != LUA_OK) return pop_message(env, L);
  s = lua_tolstring(L, -1, &n);
  r = to_jbytes(env, s != NULL ? s : "", s != NULL ? n : 0);
  lua_pop(L, 1);
  return r;
}

jint JFUNC(nGetTop)(JNIEnv *env, jclass cls, jlong p) {
  (void)env; (void)cls;
  return lua_gettop(STATE(p));
}

void JFUNC(nSetTop)(JNIEnv *env, jclass cls, jlong p, jint idx) {
  (void)env; (void)cls;
  lua_settop(STATE(p), idx);
}

jboolean JFUNC(nCheckStack)(JNIEnv *env, jclass cls, jlong p, jint n) {
  (void)env; (void)cls;
  return lua_checkstack(STATE(p), n) ? JNI_TRUE : JNI_FALSE;
}

void JFUNC(nPushValue)(JNIEnv *env, jclass cls, jlong p, jint idx) {
  (void)env; (void)cls;
  lua_pushvalue(STATE(p), idx);
}

void JFUNC(nRemove)(JNIEnv *env, jclass cls, jlong p, jint idx) {
  (void)env; (void)cls;
  lua_remove(STATE(p), idx);
}

void JFUNC(nPushNil)(JNIEnv *env, jclass cls, jlong p) {
  (void)env; (void)cls;
  lua_pushnil(STATE(p));
}

void JFUNC(nPushBoolean)(JNIEnv *env, jclass cls, jlong p, jboolean b) {
  (void)env; (void)cls;
  lua_pushboolean(STATE(p), b);
}

void JFUNC(nPushInteger)(JNIEnv *env, jclass cls, jlong p, jlong v) {
  (void)env; (void)cls;
  lua_pushinteger(STATE(p), (lua_Integer)v);
}

void JFUNC(nPushNumber)(JNIEnv *env, jclass cls, jlong p, jdouble v) {
  (void)env; (void)cls;
  lua_pushnumber(STATE(p), (lua_Number)v);
}

/* a light userdata is a pointer value that compares and hashes by value and survives persisting; the Java side
   stores an id in it */
void JFUNC(nPushLightUserdata)(JNIEnv *env, jclass cls, jlong p, jlong v) {
  (void)env; (void)cls;
  lua_pushlightuserdata(STATE(p), (void *)(intptr_t)v);
}

jlong JFUNC(nToLightUserdata)(JNIEnv *env, jclass cls, jlong p, jint idx) {
  (void)env; (void)cls;
  return lua_type(STATE(p), idx) == LUA_TLIGHTUSERDATA ? (jlong)(intptr_t)lua_touserdata(STATE(p), idx) : 0;
}

jboolean JFUNC(nPushBytes)(JNIEnv *env, jclass cls, jlong p, jbyteArray a) {
  lua_State *L = STATE(p);
  jsize n = (*env)->GetArrayLength(env, a);
  char *buf = (char *)malloc((size_t)n + 1);
  Op op;
  jboolean ok;
  (void)cls;
  if (buf == NULL) return JNI_FALSE;
  (*env)->GetByteArrayRegion(env, a, 0, n, (jbyte *)buf);
  op.s = buf;
  op.n = (size_t)n;
  ok = guarded(L, op_pushbytes, &op, 0) ? JNI_TRUE : JNI_FALSE;
  free(buf);
  return ok;
}

jboolean JFUNC(nPushFunction)(JNIEnv *env, jclass cls, jlong p, jint id) {
  Op op;
  (void)env; (void)cls;
  op.v = id;
  return guarded(STATE(p), op_pushfunction, &op, 0) ? JNI_TRUE : JNI_FALSE;
}

/* whether a function on the stack has a local that the transpiler made to count a handle, and that is not counted yet: a
   __c_ that is false, or the table __l that may hold some */
jboolean JFUNC(nHasUncountedLocals)(JNIEnv *env, jclass cls, jlong p) {
  lua_State *L = STATE(p);
  lua_Debug ar;
  int level;
  (void)env; (void)cls;
  if (!lua_checkstack(L, 1)) return JNI_TRUE;
  for (level = 0; lua_getstack(L, level, &ar); level++) {
    const char *name;
    int i;
    for (i = 1; (name = lua_getlocal(L, &ar, i)) != NULL; i++) {
      int uncounted = name[0] == '_' && name[1] == '_'
          && (strcmp(name, "__l") == 0
              || (strncmp(name, "__c_", 4) == 0 && lua_isboolean(L, -1) && !lua_toboolean(L, -1)));
      lua_pop(L, 1);
      if (uncounted) return JNI_TRUE;
    }
  }
  return JNI_FALSE;
}

jint JFUNC(nType)(JNIEnv *env, jclass cls, jlong p, jint idx) {
  (void)env; (void)cls;
  return lua_type(STATE(p), idx);
}

jboolean JFUNC(nToBoolean)(JNIEnv *env, jclass cls, jlong p, jint idx) {
  (void)env; (void)cls;
  return lua_toboolean(STATE(p), idx) ? JNI_TRUE : JNI_FALSE;
}

jboolean JFUNC(nIsInteger)(JNIEnv *env, jclass cls, jlong p, jint idx) {
  (void)env; (void)cls;
  return lua_isinteger(STATE(p), idx) ? JNI_TRUE : JNI_FALSE;
}

/* a number, or a string that converts to one */
jboolean JFUNC(nIsNumber)(JNIEnv *env, jclass cls, jlong p, jint idx) {
  (void)env; (void)cls;
  return lua_isnumber(STATE(p), idx) ? JNI_TRUE : JNI_FALSE;
}

static void op_where(lua_State *L, void *ud) { (void)ud; luaL_where(L, 1); }

/* the position ("chunk:line: ") of the Lua code that called the running function, empty if none; what luaL_error puts
   in front of its message */
jbyteArray JFUNC(nWhere)(JNIEnv *env, jclass cls, jlong p) {
  lua_State *L = STATE(p);
  size_t n = 0;
  const char *s;
  jbyteArray r;
  (void)cls;
  if (!lua_checkstack(L, 2) || wc_protect(L, op_where, NULL) != LUA_OK) return to_jbytes(env, "", 0);
  s = lua_tolstring(L, -1, &n);
  r = to_jbytes(env, s != NULL ? s : "", s != NULL ? n : 0);
  lua_pop(L, 1);
  return r;
}

/* integer value of a number (floats with an exact integer value too, strings that look like one), else 0 */
jlong JFUNC(nToInteger)(JNIEnv *env, jclass cls, jlong p, jint idx) {
  (void)env; (void)cls;
  return (jlong)lua_tointeger(STATE(p), idx);
}

jdouble JFUNC(nToNumber)(JNIEnv *env, jclass cls, jlong p, jint idx) {
  (void)env; (void)cls;
  return (jdouble)lua_tonumber(STATE(p), idx);
}

/* the bytes of a string or number (numbers are converted in place); null for other types and when the
   conversion runs out of memory */
jbyteArray JFUNC(nToBytes)(JNIEnv *env, jclass cls, jlong p, jint idx) {
  lua_State *L = STATE(p);
  Op op;
  (void)cls;
  op.idx = idx;
  op.s = NULL;
  op.n = 0;
  if (lua_type(L, idx) == LUA_TNUMBER) {
    if (!guarded(L, op_tolstring, &op, 0)) return NULL;
  }
  else {
    op_tolstring(L, &op);
  }
  return op.s != NULL ? to_jbytes(env, op.s, op.n) : NULL;
}

jlong JFUNC(nRawLen)(JNIEnv *env, jclass cls, jlong p, jint idx) {
  (void)env; (void)cls;
  return (jlong)lua_rawlen(STATE(p), idx);
}

jboolean JFUNC(nNewTable)(JNIEnv *env, jclass cls, jlong p) {
  Op op;
  (void)env; (void)cls;
  return guarded(STATE(p), op_newtable, &op, 0) ? JNI_TRUE : JNI_FALSE;
}

static char *name_to_c(JNIEnv *env, jbyteArray name) {
  jsize nn = (*env)->GetArrayLength(env, name);
  char *nm = (char *)malloc((size_t)nn + 1);
  if (nm == NULL) return NULL;
  (*env)->GetByteArrayRegion(env, name, 0, nn, (jbyte *)nm);
  nm[nn] = 0;
  return nm;
}

/* the type of the pushed value, or -2 when out of memory */
jint JFUNC(nRawGetField)(JNIEnv *env, jclass cls, jlong p, jint idx, jbyteArray name) {
  lua_State *L = STATE(p);
  char *nm = name_to_c(env, name);
  Op op;
  jint t = -2;
  (void)cls;
  if (nm == NULL) return -2;
  op.s = nm;
  op.idx = lua_absindex(L, idx);
  if (guarded(L, op_getfield, &op, 0)) t = op.type;
  free(nm);
  return t;
}

/* pops the value; false when out of memory (the value is popped then too) */
jboolean JFUNC(nRawSetField)(JNIEnv *env, jclass cls, jlong p, jint idx, jbyteArray name) {
  lua_State *L = STATE(p);
  char *nm = name_to_c(env, name);
  Op op;
  jboolean ok;
  (void)cls;
  if (nm == NULL) {
    lua_pop(L, 1);
    return JNI_FALSE;
  }
  op.s = nm;
  op.idx = lua_absindex(L, idx);
  ok = guarded(L, op_setfield, &op, 1) ? JNI_TRUE : JNI_FALSE;
  free(nm);
  return ok;
}

jint JFUNC(nRawGetI)(JNIEnv *env, jclass cls, jlong p, jint idx, jlong i) {
  (void)env; (void)cls;
  return lua_rawgeti(STATE(p), idx, (lua_Integer)i);
}

jboolean JFUNC(nRawSetI)(JNIEnv *env, jclass cls, jlong p, jint idx, jlong i) {
  lua_State *L = STATE(p);
  Op op;
  (void)env; (void)cls;
  op.idx = lua_absindex(L, idx);
  op.v = i;
  return guarded(L, op_seti, &op, 1) ? JNI_TRUE : JNI_FALSE;
}

/* key on top: replaces it by the value */
jint JFUNC(nRawGet)(JNIEnv *env, jclass cls, jlong p, jint idx) {
  (void)env; (void)cls;
  return lua_rawget(STATE(p), idx);
}

/* key and value on top: removes both */
jboolean JFUNC(nRawSet)(JNIEnv *env, jclass cls, jlong p, jint idx) {
  lua_State *L = STATE(p);
  Op op;
  (void)env; (void)cls;
  op.idx = lua_absindex(L, idx);
  return guarded(L, op_rawset, &op, 2) ? JNI_TRUE : JNI_FALSE;
}

jint JFUNC(nGetGlobal)(JNIEnv *env, jclass cls, jlong p, jbyteArray name) {
  lua_State *L = STATE(p);
  char *nm = name_to_c(env, name);
  Op op;
  jint t = -2;
  (void)cls;
  if (nm == NULL) return -2;
  op.s = nm;
  if (guarded(L, op_getglobal, &op, 0)) t = op.type;
  free(nm);
  return t;
}

/* pops the value */
jboolean JFUNC(nSetGlobal)(JNIEnv *env, jclass cls, jlong p, jbyteArray name) {
  lua_State *L = STATE(p);
  char *nm = name_to_c(env, name);
  Op op;
  jboolean ok;
  (void)cls;
  if (nm == NULL) {
    lua_pop(L, 1);
    return JNI_FALSE;
  }
  op.s = nm;
  ok = guarded(L, op_setglobal, &op, 1) ? JNI_TRUE : JNI_FALSE;
  free(nm);
  return ok;
}

void JFUNC(nSetOperationLimit)(JNIEnv *env, jclass cls, jlong p, jlong limit, jboolean own) {
  JState *js = JS(p);
  (void)env; (void)cls;
  js->op_limit = limit > 0 ? limit : 0;
  js->op_left = js->op_limit;
  js->op_own = own;
  js->op_step = limit >= 10000 ? 1000 : limit >= 10 ? (int)(limit / 10) : 1;
  apply_hook(js, js->L);
}

static void op_ref(lua_State *L, void *ud) { Op *o = (Op *)ud; o->idx = luaL_ref(L, LUA_REGISTRYINDEX); }

/* keeps the value on top in the registry and pops it; the reference, or LUA_NOREF when out of memory */
jint JFUNC(nReference)(JNIEnv *env, jclass cls, jlong p) {
  Op op;
  (void)env; (void)cls;
  return guarded(STATE(p), op_ref, &op, 1) ? op.idx : LUA_NOREF;
}

void JFUNC(nReleaseReference)(JNIEnv *env, jclass cls, jlong p, jint ref) {
  (void)env; (void)cls;
  luaL_unref(STATE(p), LUA_REGISTRYINDEX, ref);
}

/* pushes the value; false when there is no room on the stack */
jboolean JFUNC(nPushReference)(JNIEnv *env, jclass cls, jlong p, jint ref) {
  (void)env; (void)cls;
  if (!lua_checkstack(STATE(p), 1)) return JNI_FALSE;
  lua_rawgeti(STATE(p), LUA_REGISTRYINDEX, ref);
  return JNI_TRUE;
}

/* calls the kept function with the number, for no result; as nCall otherwise */
jbyteArray JFUNC(nCallReference)(JNIEnv *env, jclass cls, jlong jsp, jlong p, jint ref, jlong argument, jboolean reset) {
  JState *js = JS(jsp);
  lua_State *L = STATE(p);
  int rc;
  (void)cls;
  js->env = env;
  if (reset) js->op_left = js->op_limit;
  if (!lua_checkstack(L, 3)) return to_jbytes(env, "stack overflow", 14);
  lua_pushcfunction(L, msgh);
  lua_rawgeti(L, LUA_REGISTRYINDEX, ref);
  lua_pushinteger(L, (lua_Integer)argument);
  rc = lua_pcall(L, 1, 0, -3);
  if (rc != LUA_OK) {
    lua_remove(L, -2);
    return pop_message(env, L);
  }
  lua_pop(L, 1);
  return NULL;
}

typedef struct {
  lua_State *co;
  int ref;
} NewCo;

static void op_newcoroutine(lua_State *L, void *ud) {
  NewCo *nc = (NewCo *)ud;
  nc->co = lua_newthread(L);
  nc->ref = luaL_ref(L, LUA_REGISTRYINDEX);  /* pops the thread: the registry keeps it alive */
}

/* takes the function on top of the stack into a new coroutine; values[0] = handle, values[1] = registry reference */
static jboolean new_coroutine(JState *js, lua_State *L) {
  NewCo nc;
  int top;
  if (!lua_checkstack(L, 2) || lua_type(L, -1) != LUA_TFUNCTION) return JNI_FALSE;
  nc.co = NULL;
  nc.ref = LUA_NOREF;
  top = lua_gettop(L);
  if (wc_protect(L, op_newcoroutine, &nc) != LUA_OK || !lua_checkstack(nc.co, 1)) {
    lua_settop(L, top - 1);
    return JNI_FALSE;
  }
  lua_xmove(L, nc.co, 1);
  apply_hook(js, nc.co);
  js->values[0] = (int64_t)(intptr_t)nc.co;
  js->values[1] = nc.ref;
  return JNI_TRUE;
}

jboolean JFUNC(nNewCoroutine)(JNIEnv *env, jclass cls, jlong jsp, jlong p) {
  (void)env; (void)cls;
  return new_coroutine(JS(jsp), STATE(p));
}

/* the same with the function at the index of the kept table, which stays where it is */
jboolean JFUNC(nNewCoroutineOf)(JNIEnv *env, jclass cls, jlong jsp, jlong p, jint table, jlong index) {
  lua_State *L = STATE(p);
  (void)env; (void)cls;
  if (!lua_checkstack(L, 4)) return JNI_FALSE;
  lua_rawgeti(L, LUA_REGISTRYINDEX, table);
  lua_rawgeti(L, -1, (lua_Integer)index);
  lua_remove(L, -2);
  if (lua_type(L, -1) != LUA_TFUNCTION) {
    lua_pop(L, 1);
    return JNI_FALSE;
  }
  return new_coroutine(JS(jsp), L);
}

/* puts the function at the index of the kept table into a coroutine that was kept */
static jboolean reuse(JState *js, lua_State *L, lua_State *C, jint table, jlong index) {
  if (!lua_checkstack(L, 2) || !lua_checkstack(C, 1)) return JNI_FALSE;
  lua_rawgeti(L, LUA_REGISTRYINDEX, table);
  lua_rawgeti(L, -1, (lua_Integer)index);
  if (lua_type(L, -1) != LUA_TFUNCTION) {
    lua_pop(L, 2);
    return JNI_FALSE;
  }
  lua_xmove(L, C, 1);
  lua_pop(L, 1);
  apply_hook(js, C);  /* also starts the count of its instructions anew */
  return JNI_TRUE;
}

jboolean JFUNC(nReuseCoroutine)(JNIEnv *env, jclass cls, jlong jsp, jlong p, jlong co, jint table, jlong index) {
  (void)env; (void)cls;
  return reuse(JS(jsp), STATE(p), STATE(co), table, index);
}

static void op_refthread(lua_State *L, void *ud) {
  NewCo *nc = (NewCo *)ud;
  nc->ref = luaL_ref(L, LUA_REGISTRYINDEX);  /* pops the thread that was pushed above it */
}

/* pushes the coroutine that the registry reference names */
void JFUNC(nPushCoroutine)(JNIEnv *env, jclass cls, jlong p, jint ref) {
  (void)env; (void)cls;
  lua_rawgeti(STATE(p), LUA_REGISTRYINDEX, ref);
}

/* the coroutine at idx (for example one a persisted state brought back) gets a registry reference; out as in
   nNewCoroutine */
jboolean JFUNC(nToCoroutine)(JNIEnv *env, jclass cls, jlong jsp, jlong p, jint idx, jlongArray out) {
  JState *js = JS(jsp);
  lua_State *L = STATE(p);
  NewCo nc;
  jlong r[2];
  (void)cls;
  if (lua_type(L, idx) != LUA_TTHREAD || !lua_checkstack(L, 2)) return JNI_FALSE;
  nc.co = lua_tothread(L, idx);
  nc.ref = LUA_NOREF;
  lua_pushvalue(L, idx);
  if (wc_protect(L, op_refthread, &nc) != LUA_OK) {
    lua_pop(L, 1);
    return JNI_FALSE;
  }
  apply_hook(js, nc.co);
  r[0] = (jlong)(intptr_t)nc.co;
  r[1] = nc.ref;
  (*env)->SetLongArrayRegion(env, out, 0, 2, r);
  return JNI_TRUE;
}

/* true if the coroutine was kept, as the caller wished and as nothing can tell it from a new one */
jboolean JFUNC(nReleaseCoroutine)(JNIEnv *env, jclass cls, jlong p, jlong co, jint ref, jboolean keep) {
  (void)env; (void)cls;
  if (keep && wc_reusable(STATE(co))) return JNI_TRUE;
  luaL_unref(STATE(p), LUA_REGISTRYINDEX, ref);
  return JNI_FALSE;
}

/* resumes co with the nargs values on top of the stack of from; the yielded or returned values are moved to the
   stack of from. Result: status | (number of values << 8); status 0 = finished, 1 = yielded, else an error.
   With takeFirst the values of a coroutine that finished do not go to the stack of from: the first of them, nil if
   there is none, comes as status | (its type as passed << 8) and values[0]; one that cannot cross that way, a text
   or an object of Lua, is the only one moved to the stack of from. */
static jlong resume(JNIEnv *env, JState *js, jlong from, jlong co, jint nargs, jboolean takeFirst) {
  lua_State *F = STATE(from);
  lua_State *C = STATE(co);
  int nres = 0;
  int status;
  js->env = env;
  if (!lua_checkstack(C, nargs + 1)) {
    lua_pop(F, nargs);
    return 100;  /* no room on a stack: nothing was resumed */
  }
  lua_xmove(F, C, nargs);
  status = lua_resume(C, F, nargs);
  if (status == LUA_OK || status == LUA_YIELD) {
    nres = lua_gettop(C);  /* a yield leaves exactly its values in the frame */
    if (takeFirst && status == LUA_OK) {
      int type;
      lua_settop(C, 1);
      type = pass_value(js, 0, C, 1);
      if (type >= LUA_TSTRING && type != PASSED_INTEGER) {
        if (!lua_checkstack(F, 1)) return 100;
        lua_xmove(C, F, 1);
      }
      else {
        lua_settop(C, 0);
      }
      return (jlong)status | ((jlong)type << 8);
    }
    if (!lua_checkstack(F, nres)) {
      lua_pop(C, nres);
      return 100;  /* no room on a stack: nothing was resumed */
    }
    lua_xmove(C, F, nres);
    return (jlong)status | ((jlong)nres << 8);
  }
  return status;
}

static jlong resume_counted(JNIEnv *env, JState *js, jlong from, jlong co, jint nargs, jboolean reset,
                            jboolean takeFirst) {
  int64_t outer = js->op_left;
  jlong result;
  if (reset || js->op_own) js->op_left = js->op_limit;
  result = resume(env, js, from, co, nargs, takeFirst);
  if (!reset && js->op_own) js->op_left = outer;
  return result;
}

jlong JFUNC(nResume)(JNIEnv *env, jclass cls, jlong jsp, jlong from, jlong co, jint nargs, jboolean reset,
                     jboolean takeFirst) {
  (void)cls;
  return resume_counted(env, JS(jsp), from, co, nargs, reset, takeFirst);
}

/* nReuseCoroutine, nResume for the first result and the question of nReleaseCoroutine in one: a short function that
   never waits is called thousands of times a step. Until the coroutine yields or ends, or values[PASSED] changes, the
   two Java functions with these ids (-1 for none) answer it with the light userdata. Result: as nResume, with
   RUN_REUSABLE if the coroutine can be kept; 101 if there is no function at the index or no room for it */
#define RUN_REUSABLE ((jlong)1 << 40)
jlong JFUNC(nRun)(JNIEnv *env, jclass cls, jlong jsp, jlong from, jlong co, jint table, jlong index, jboolean reset,
                  jint function1, jlong answer1, jint function2, jlong answer2) {
  JState *js = JS(jsp);
  lua_State *C = STATE(co);
  lua_State *answered = js->answered;
  int64_t time = js->answered_time;
  jint functions[ANSWERS];
  int64_t answers[ANSWERS];
  jlong result;
  (void)cls;
  if (!reuse(js, STATE(from), C, table, index)) return 101;
  memcpy(functions, js->answer_functions, sizeof(functions));
  memcpy(answers, js->answers, sizeof(answers));
  js->answered = C;
  js->answered_time = js->values[PASSED];
  js->answer_functions[0] = function1;
  js->answers[0] = answer1;
  js->answer_functions[1] = function2;
  js->answers[1] = answer2;
  result = resume_counted(env, js, from, co, 0, reset, JNI_TRUE);
  js->answered = answered;
  js->answered_time = time;
  memcpy(js->answer_functions, functions, sizeof(functions));
  memcpy(js->answers, answers, sizeof(answers));
  if ((result & 0xFF) == LUA_OK && wc_reusable(C)) result |= RUN_REUSABLE;
  return result;
}

static void op_traceback(lua_State *L, void *ud) {
  Op *o = (Op *)ud;
  lua_State *C = (lua_State *)(intptr_t)o->v;
  const char *msg = lua_tostring(C, -1);
  lua_Debug ar;
  if (msg == NULL) msg = lua_pushfstring(C, "(error object is a %s value)", luaL_typename(C, -1));
  /* one refused before its first function has no place of its own (too many wait for one another) */
  luaL_traceback(L, lua_getstack(C, 0, &ar) ? C : L, msg, 0);
}

/* the message of the error that ended the coroutine (still on top of its stack), with a traceback of where it
   stopped; the message is popped from the coroutine */
jbyteArray JFUNC(nCoroutineError)(JNIEnv *env, jclass cls, jlong from, jlong co) {
  lua_State *F = STATE(from);
  lua_State *C = STATE(co);
  Op op;
  jbyteArray r;
  size_t n;
  const char *m;
  (void)cls;
  op.v = (jlong)(intptr_t)C;
  if (!lua_checkstack(F, 4) || !guarded(F, op_traceback, &op, 0)) {
    lua_pop(C, 1);
    return to_jbytes(env, "error", 5);
  }
  m = lua_tolstring(F, -1, &n);
  r = to_jbytes(env, m != NULL ? m : "error", m != NULL ? n : 5);
  lua_pop(F, 1);
  lua_pop(C, 1);
  return r;
}

/* --- persistence (Eris): the state of the Lua values, suspended coroutines included, as bytes */

#include "eris.h"

#define PERM_JAVA "__wc.java"

/* adds the engine's own permanents to the table on top: the Java function trampoline, the library functions */
static void add_perms(lua_State *L, int forUnpersist) {
  if (forUnpersist) {
    lua_pushstring(L, PERM_JAVA);
    lua_pushcfunction(L, java_function);
  }
  else {
    lua_pushcfunction(L, java_function);
    lua_pushstring(L, PERM_JAVA);
  }
  lua_rawset(L, -3);
  wc_populateperms(L, forUnpersist);
}

/* the permanents the caller gave (object -> name), as they are or inverted, into the table below them on top */
static void copy_perms(lua_State *L, int user, int forUnpersist) {
  int dest = lua_gettop(L);
  if (lua_type(L, user) != LUA_TTABLE) return;
  lua_pushnil(L);
  while (lua_next(L, user) != 0) {  /* key value */
    if (forUnpersist) {
      lua_pushvalue(L, -1);  /* key value value */
      lua_pushvalue(L, -3);  /* key value value key: dest[name] = object */
    }
    else {
      lua_pushvalue(L, -2);
      lua_pushvalue(L, -2);
    }
    lua_rawset(L, dest);
    lua_pop(L, 1);
  }
}

/* arguments: value, permanents or nil; returns the bytes */
static int persist_all(lua_State *L) {
  lua_settop(L, 2);
  lua_newtable(L);  /* 3: permanents */
  add_perms(L, 0);
  copy_perms(L, 2, 0);
  eris_persist(L, 3, 1);
  return 1;
}

/* arguments: bytes (light userdata, length), permanents or nil, how many objects had numbers before the permanents were
   collected; returns the value */
static int unpersist_all(lua_State *L) {
  const char *data = (const char *)lua_touserdata(L, 1);
  size_t n = (size_t)lua_tointeger(L, 2);
  unsigned int objects = (unsigned int)lua_tointeger(L, 4);
  lua_settop(L, 3);
  lua_newtable(L);  /* 4: permanents */
  add_perms(L, 1);
  copy_perms(L, 3, 1);
  wc_forgetobjects(L, objects);
  lua_pushlstring(L, data, n);  /* 5 */
  eris_unpersist(L, 4, 5);
  return 1;
}

/* the bytes of the value at idx, or null when it cannot be persisted (the message: nTakeError); objects: how many had
   numbers before the save began, whose own tables number the rest */
jbyteArray JFUNC(nPersist)(JNIEnv *env, jclass cls, jlong jsp, jlong p, jint idx, jint permsIdx, jlong objects) {
  JState *js = JS(jsp);
  lua_State *L = STATE(p);
  jbyteArray r;
  size_t n;
  const char *s;
  int rc;
  (void)cls;
  js->env = env;
  idx = lua_absindex(L, idx);
  if (permsIdx != 0) permsIdx = lua_absindex(L, permsIdx);
  if (!lua_checkstack(L, 6)) return NULL;
  lua_pushcfunction(L, persist_all);
  lua_pushvalue(L, idx);
  if (permsIdx != 0) lua_pushvalue(L, permsIdx);
  else lua_pushnil(L);
  wc_saveobjects(L, (unsigned int)objects);
  rc = lua_pcall(L, 2, 1, 0);
  wc_forgetobjects(L, (unsigned int)objects);
  if (rc != LUA_OK) {
    free(js->last_error);
    s = lua_tolstring(L, -1, &n);
    js->last_error = (char *)malloc(n + 1);
    if (js->last_error != NULL) {
      memcpy(js->last_error, s != NULL ? s : "", s != NULL ? n : 0);
      js->last_error[s != NULL ? n : 0] = 0;
    }
    lua_pop(L, 1);
    return NULL;
  }
  s = lua_tolstring(L, -1, &n);
  r = to_jbytes(env, s, n);
  lua_pop(L, 1);
  return r;
}

/* pushes the value; false when it failed (see nTakeError) */
jboolean JFUNC(nUnpersist)(JNIEnv *env, jclass cls, jlong jsp, jlong p, jbyteArray data, jint permsIdx, jlong objects) {
  JState *js = JS(jsp);
  lua_State *L = STATE(p);
  jsize n = (*env)->GetArrayLength(env, data);
  char *buf = (char *)malloc((size_t)n + 1);
  size_t m;
  const char *s;
  int rc;
  (void)cls;
  js->env = env;
  if (buf == NULL || !lua_checkstack(L, 7)) {
    free(buf);
    return JNI_FALSE;
  }
  (*env)->GetByteArrayRegion(env, data, 0, n, (jbyte *)buf);
  if (permsIdx != 0) permsIdx = lua_absindex(L, permsIdx);
  lua_pushcfunction(L, unpersist_all);
  lua_pushlightuserdata(L, buf);
  lua_pushinteger(L, n);
  if (permsIdx != 0) lua_pushvalue(L, permsIdx);
  else lua_pushnil(L);
  lua_pushinteger(L, (lua_Integer)objects);
  /* what is read is put together without the barriers a collection under way would need */
  lua_gc(L, LUA_GCSTOP, 0);
  rc = lua_pcall(L, 4, 1, 0);
  lua_gc(L, LUA_GCRESTART, 0);
  free(buf);
  if (rc != LUA_OK) {
    free(js->last_error);
    s = lua_tolstring(L, -1, &m);
    js->last_error = (char *)malloc(m + 1);
    if (js->last_error != NULL) {
      memcpy(js->last_error, s != NULL ? s : "", s != NULL ? m : 0);
      js->last_error[s != NULL ? m : 0] = 0;
    }
    lua_pop(L, 1);
    return JNI_FALSE;
  }
  return JNI_TRUE;
}

jbyteArray JFUNC(nTakeError)(JNIEnv *env, jclass cls, jlong jsp) {
  JState *js = JS(jsp);
  jbyteArray r;
  (void)cls;
  if (js->last_error == NULL) return to_jbytes(env, "error", 5);
  r = to_jbytes(env, js->last_error, strlen(js->last_error));
  free(js->last_error);
  js->last_error = NULL;
  return r;
}

jlong JFUNC(nObjects)(JNIEnv *env, jclass cls, jlong p) {
  (void)env; (void)cls;
  return (jlong)wc_objects(STATE(p));
}

static void op_copytable(lua_State *L, void *ud) { wc_copytable(L, ((Op *)ud)->idx); }

jboolean JFUNC(nCopyTable)(JNIEnv *env, jclass cls, jlong p, jint idx) {
  Op op;
  (void)env; (void)cls;
  op.idx = lua_absindex(STATE(p), idx);
  return guarded(STATE(p), op_copytable, &op, 0) ? JNI_TRUE : JNI_FALSE;
}

void JFUNC(nExchangeTables)(JNIEnv *env, jclass cls, jlong p, jint a, jint b) {
  (void)env; (void)cls;
  wc_exchangetables(STATE(p), a, b);
}

jboolean JFUNC(nGetMetatable)(JNIEnv *env, jclass cls, jlong p, jint idx) {
  (void)env; (void)cls;
  return lua_getmetatable(STATE(p), idx) ? JNI_TRUE : JNI_FALSE;
}

/* the table or nil on top, popped; a string or light userdata at idx stands for all values of its type */
void JFUNC(nSetMetatable)(JNIEnv *env, jclass cls, jlong p, jint idx) {
  (void)env; (void)cls;
  lua_setmetatable(STATE(p), idx);
}
