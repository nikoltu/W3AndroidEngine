/*
** What the script library asks of the C library that depends on the language of the user, as the C locale has it.
*/
#ifndef wclocale_h
#define wclocale_h

#include <stddef.h>

int wc_snprintf (char *s, size_t sz, const char *fmt, ...);
double wc_strtod (const char *s, char **endptr);

/* the character classes of ASCII; no byte of 128 and above is in any of them */
static inline int wc_isdigit (int c) { return c >= '0' && c <= '9'; }
static inline int wc_islower (int c) { return c >= 'a' && c <= 'z'; }
static inline int wc_isupper (int c) { return c >= 'A' && c <= 'Z'; }
static inline int wc_isalpha (int c) { return wc_islower(c) || wc_isupper(c); }
static inline int wc_isalnum (int c) { return wc_isalpha(c) || wc_isdigit(c); }
static inline int wc_isgraph (int c) { return c > ' ' && c < 127; }
static inline int wc_ispunct (int c) { return wc_isgraph(c) && !wc_isalnum(c); }
static inline int wc_iscntrl (int c) { return (c >= 0 && c < ' ') || c == 127; }
static inline int wc_isspace (int c) { return c == ' ' || (c >= '\t' && c <= '\r'); }
static inline int wc_isxdigit (int c) { return wc_isdigit(c) || (c >= 'a' && c <= 'f') || (c >= 'A' && c <= 'F'); }
static inline int wc_tolower (int c) { return wc_isupper(c) ? c + ('a' - 'A') : c; }
static inline int wc_toupper (int c) { return wc_islower(c) ? c - ('a' - 'A') : c; }

#endif
