/* SPDX-License-Identifier: GPL-3.0-only */
#ifndef ROTATE_TIMING_H
#define ROTATE_TIMING_H

#include <stdio.h>
#include <string.h>
#include "app.h"
#include "db.h"
#include "panel.h"

/* Kept on the device like the selected core. Use the owning shelf and
 * the complete file name even from Favorites and Collections. */
static inline int rotate_game_option(const system_cfg *s, const char *file,
                                     bool skip, int direction)
{
	char key[CFG_STR + LIB_PATH + 32], value[24];
	int n, choice = 0;
	const int count = skip ? 2 : 3;

	if (!db_dev() || !file || !*file) return 0;
	n = snprintf(key, sizeof key, "rotate.%s.%s.%s", skip ? "late" : "pace", s->tag, file);
	if (n < 0 || (size_t)n >= sizeof key) return 0;
	if (db_get_str(db_dev(), key, value, sizeof value, NULL)) {
		if (skip) choice = !strcmp(value, "late");
		else if (!strcmp(value, "smooth")) choice = 1;
		else if (!strcmp(value, "exact")) choice = 2;
	}
	if (direction) {
		int next = (choice + count + (direction < 0 ? -1 : 1)) % count;
		if (next) {
			const char *word = skip ? "late" : next == 1 ? "smooth" : "exact";
			if (db_set_str(db_dev(), key, word)) choice = next;
		} else if (db_del(db_dev(), key)) choice = 0;
	}
	return choice;
}

static inline const char *rotate_game_pace(const system_cfg *s, const char *file)
{
	int choice = s->pace[0] ? rotate_game_option(s, file, false, 0) : 0;

	return choice == 1 ? "smooth" : choice == 2 ? "exact" : pacing_id(pacing_load(s));
}
#endif
