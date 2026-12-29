// SPDX-License-Identifier: GPL-2.0
/*
 * Bench only. Records PMU, AP, AON and GIC state at the last point before the
 * firmware suspend call and prints it after resume. "clear" lists register
 * bits to drop for that one suspend: addr:mask,addr:mask (hex, physical).
 */
#include <linux/arm-smccc.h>
#include <linux/debugfs.h>
#include <linux/io.h>
#include <linux/math64.h>
#include <linux/module.h>
#include <linux/seq_file.h>
#include <linux/slab.h>
#include <linux/string.h>
#include <linux/syscore_ops.h>
#include <asm/arch_timer.h>

static char clear[256];
module_param_string(clear, clear, sizeof(clear), 0644);
/* "poke": one addr:value written at suspend and not restored. */
static char poke[256];
module_param_string(poke, poke, sizeof(poke), 0644);
static u64 cnt0, cnt1, stat[4];

struct win { u32 pa; u32 len; const char *name; void __iomem *va; u32 *buf; };
static struct win w[] = {
	{ 0x327e0000, 0x8b4, "pmu" }, { 0x20100000, 0xd4, "ap_ahb" },
	{ 0x71000000, 0x20, "ap_apb" }, { 0x327d0000, 0x40c, "aon" },
	{ 0x12000100, 0x40, "gicd_en" }, { 0x12000200, 0x40, "gicd_pend" },
	{ 0x12050100, 0x4, "gicr0_en" }, { 0x12050200, 0x4, "gicr0_pend" },
};
#define MAXC 16
static struct { void __iomem *va; u32 pa, val; } pk[MAXC];
static int np;
static struct { void __iomem *va; u32 pa, old, mask, seen; } c[MAXC];
static int nc;
static bool taken;
static struct dentry *d;

static int sd_suspend(void *data)
{
	int i, j;

	for (i = 0; i < nc; i++) {
		c[i].old = readl(c[i].va);
		writel(c[i].old & ~c[i].mask, c[i].va);
		c[i].seen = readl(c[i].va);
	}
	for (i = 0; i < ARRAY_SIZE(w); i++)
		for (j = 0; j < w[i].len / 4; j++)
			w[i].buf[j] = readl(w[i].va + j * 4);
	for (i = 0; i < np; i++)
		writel(pk[i].val, pk[i].va);
	taken = true;
	cnt0 = __arch_counter_get_cntpct();
	return 0;
}

static void sd_resume(void *data)
{
	static const u32 lvl[] = { 0x10000, 0x01010000, 0x02010000, 0x02020000 };
	struct arm_smccc_res r;
	int i;

	cnt1 = __arch_counter_get_cntpct();
	for (i = 0; i < ARRAY_SIZE(lvl); i++) {
		arm_smccc_smc(0xc4000011, 0, lvl[i], 0, 0, 0, 0, 0, &r);
		stat[i] = r.a0;
	}
	while (nc) {
		nc--;
		writel(c[nc].old, c[nc].va);
	}
}

static const struct syscore_ops sd_ops = { .suspend = sd_suspend, .resume = sd_resume };
static struct syscore sd = { .ops = &sd_ops };

static int dump_show(struct seq_file *s, void *unused)
{
	int i, j;

	if (!taken)
		return 0;
	for (i = 0; i < ARRAY_SIZE(w); i++)
		for (j = 0; j < w[i].len / 4; j++)
			if (w[i].buf[j])
				seq_printf(s, "%s %03x %08x\n", w[i].name, j * 4, w[i].buf[j]);
	seq_printf(s, "counter ran %llu ms\nstat_count %lld %lld %lld %lld\n",
		   div_u64((cnt1 - cnt0) * 1000, arch_timer_get_cntfrq()),
		   stat[0], stat[1], stat[2], stat[3]);
	for (i = 0; i < MAXC && c[i].va; i++)
		seq_printf(s, "cleared %08x mask %08x old %08x seen %08x\n",
			   c[i].pa, c[i].mask, c[i].old, c[i].seen);
	return 0;
}
DEFINE_SHOW_ATTRIBUTE(dump);

static int __init sd_init(void)
{
	char *p = clear, *t;
	int i;

	for (i = 0; i < ARRAY_SIZE(w); i++) {
		w[i].va = ioremap(w[i].pa, w[i].len);
		w[i].buf = kzalloc(w[i].len, GFP_KERNEL);
		if (!w[i].va || !w[i].buf)
			return -ENOMEM; /* bench module: leak on this path */
	}
	while ((t = strsep(&p, ",")) && nc < MAXC) {
		if (sscanf(t, "%x:%x", &c[nc].pa, &c[nc].mask) != 2)
			continue;
		c[nc].va = ioremap(c[nc].pa, 4);
		if (!c[nc].va)
			return -ENOMEM;
		nc++;
	}
	p = poke;
	while ((t = strsep(&p, ",")) && np < MAXC) {
		if (sscanf(t, "%x:%x", &pk[np].pa, &pk[np].val) != 2)
			continue;
		pk[np].va = ioremap(pk[np].pa, 4);
		if (!pk[np].va)
			return -ENOMEM;
		np++;
	}
	d = debugfs_create_file("sleepdump", 0400, NULL, NULL, &dump_fops);
	register_syscore(&sd);
	return 0;
}

static void __exit sd_exit(void)
{
	int i;

	unregister_syscore(&sd);
	debugfs_remove(d);
	for (i = 0; i < ARRAY_SIZE(w); i++) {
		iounmap(w[i].va);
		kfree(w[i].buf);
	}
	for (i = 0; i < MAXC && c[i].va; i++)
		iounmap(c[i].va);
	for (i = 0; i < np; i++)
		iounmap(pk[i].va);
}
module_init(sd_init);
module_exit(sd_exit);
MODULE_DESCRIPTION("Rotate bench suspend state recorder");
MODULE_LICENSE("GPL");
