/*
** The texts of numbers as the C locale writes and reads them. Java takes over the language of the user when it starts
** on Linux and macOS; a decimal comma there would put the game out of step with one on another device.
*/
#if !defined(_WIN32)
#define _GNU_SOURCE
#endif

#include <locale.h>
#include <stdarg.h>
#include <stddef.h>
#include <stdio.h>
#include <stdlib.h>
#if defined(__APPLE__)
#include <xlocale.h>
#endif

#include "wclocale.h"

#if defined(_WIN32)

/* Nothing in the process sets another locale there: the C library starts with "C". */
int wc_snprintf (char *s, size_t sz, const char *fmt, ...) {
  va_list ap;
  int n;
  va_start(ap, fmt);
  n = vsnprintf(s, sz, fmt, ap);
  va_end(ap);
  return n;
}

double wc_strtod (const char *s, char **endptr) {
  return strtod(s, endptr);
}

#else

static locale_t c_locale (void) {
  static locale_t known;
  locale_t c = __atomic_load_n(&known, __ATOMIC_ACQUIRE);
  if (c == (locale_t)0) {
    locale_t none = (locale_t)0;
    c = newlocale(LC_ALL_MASK, "C", (locale_t)0);
    if (!__atomic_compare_exchange_n(&known, &none, c, 0, __ATOMIC_ACQ_REL, __ATOMIC_ACQUIRE)) {
      freelocale(c);  /* another thread was first */
      c = none;
    }
  }
  return c;
}

int wc_snprintf (char *s, size_t sz, const char *fmt, ...) {
  locale_t before = uselocale(c_locale());
  va_list ap;
  int n;
  va_start(ap, fmt);
  n = vsnprintf(s, sz, fmt, ap);
  va_end(ap);
  uselocale(before);
  return n;
}

double wc_strtod (const char *s, char **endptr) {
  locale_t before = uselocale(c_locale());
  double r = strtod(s, endptr);
  uselocale(before);
  return r;
}

#endif
