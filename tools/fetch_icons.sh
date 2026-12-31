#!/usr/bin/env bash
# Downloads Material Symbols Rounded (Apache 2.0) as vector drawables, outline and filled.
set -euo pipefail
base=https://raw.githubusercontent.com/google/material-design-icons/master/symbols/android
out=app/src/main/res/drawable
for name in home star calendar_month task_alt sync check_circle assignment; do
    curl -fsSL -o "$out/ic_$name.xml" "$base/$name/materialsymbolsrounded/${name}_24px.xml"
    curl -fsSL -o "$out/ic_${name}_fill.xml" "$base/$name/materialsymbolsrounded/${name}_fill1_24px.xml"
done

# Outline-only symbols.
for name in arrow_back refresh tune info logout school smartphone palette blur_on language schedule \
    event_busy expand_more more_horiz check chevron_left chevron_right cancel more_time \
    do_not_disturb_on help radio_button_unchecked notifications add edit mail person search tag done_all \
    menu_book person_add inbox send drafts delete mark_email_unread \
    mark_email_read select_all deselect close reply forward format_bold \
    format_italic format_underlined groups campaign event_note workspace_premium quiz \
    attach_file search_off; do
    curl -fsSL -o "$out/ic_$name.xml" "$base/$name/materialsymbolsrounded/${name}_24px.xml"
done
