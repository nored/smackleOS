/* SPDX-License-Identifier: MIT */
/*
 * First bytes of the Linux boot v4 kernel field on the fixed-address
 * 1H10 cboot path. The whole field, including this prefix, must be
 * covered by the authorized package. Linux's own Image is unchanged.
 * No stack, link register, memory accesses, cache or EL changes.
 */
	.text
	.balign 4
	b	.Limage
	.org	0x180000, 0
.Limage:
	.section .note.GNU-stack,"",%progbits
