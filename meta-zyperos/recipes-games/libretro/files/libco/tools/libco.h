#ifndef LIBCO_H
#define LIBCO_H
#ifdef LIBCO_C
#define thread_local
#endif
typedef void *cothread_t;
cothread_t co_active(void);
cothread_t co_create(unsigned int, void (*)(void));
void co_delete(cothread_t);
void co_switch(cothread_t);
#endif
