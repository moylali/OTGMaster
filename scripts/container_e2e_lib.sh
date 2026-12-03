# Device helpers for scripts/run_container_e2e.sh: drive Container Master's screen and the system
# picker over adb (uiautomator dumps and taps), and read through tools/saf-probe, the independent
# SAF client. Source with S=<adb serial>. Pickers differ between DocumentsUI builds (a search box,
# a search icon, a search left open from last time; "Use this folder" or "USE THIS FOLDER"), and
# each helper tries the forms seen so far.
F=/sdcard/Android/data/app.fayaz.safprobe/files
CM=app.fayaz.containermaster
dump() { adb -s "$S" exec-out uiautomator dump /dev/tty 2>/dev/null; }
center() { echo "$1" | grep -oE "$2[^>]*bounds=\"\[[0-9]+,[0-9]+\]\[[0-9]+,[0-9]+\]\"" | head -1 | grep -oE '\[[0-9]+,[0-9]+\]\[[0-9]+,[0-9]+\]' | sed -E 's/\[([0-9]+),([0-9]+)\]\[([0-9]+),([0-9]+)\]/\1 \2 \3 \4/' | awk '{print int(($1+$3)/2), int(($2+$4)/2)}'; }
on_screen() { dump | grep -q "$1"; }
tap() { local xy; xy=$(center "$(dump)" "$1"); [ -n "$xy" ] || return 1; adb -s "$S" shell input tap $xy; }
tap_any() { local p; for p in "$@"; do tap "$p" && return 0; done; echo "none on screen: $*" >&2; return 1; }
# tap_last <pattern>: taps the last node on screen matching <pattern> (tap takes the first).
tap_last() {
  local xy; xy=$(dump | grep -oE "$1[^>]*bounds=\"\[[0-9]+,[0-9]+\]\[[0-9]+,[0-9]+\]\"" | tail -1 | grep -oE '\[[0-9]+,[0-9]+\]\[[0-9]+,[0-9]+\]' \
    | sed -E 's/\[([0-9]+),([0-9]+)\]\[([0-9]+),([0-9]+)\]/\1 \2 \3 \4/' | awk '{print int(($1+$3)/2), int(($2+$4)/2)}')
  [ -n "$xy" ] || return 1; adb -s "$S" shell input tap $xy; }
# A picker left open by a case that failed stays on top of the app's own task, and the next
# case's Choose a file is then not on screen (one failed pick failed every case after it, on three
# phones): Back closes it.
cm_front() { adb -s "$S" shell am start -n $CM/.MainActivity >/dev/null 2>&1; sleep 2
  local i; for i in 1 2 3; do adb -s "$S" shell dumpsys window | grep -m1 mCurrentFocus | grep -qi documentsui || break
    adb -s "$S" shell input keyevent KEYCODE_BACK; sleep 1; done
  on_screen 'Allow Container Master to send' && tap_any 'text="Allow"' 'text="ALLOW"'; sleep 1; }
# pick <file name>: Choose a container file, search the picker for it, take it.
# picker_search: the system file picker reopens in the folder it was last in, and a search there
# covers that folder only (after the restic case, "Files in cm-restic": every later pick found
# nothing, on the Pixel 7 Pro and the Redmi 4). So it goes to Downloads, where every fixture is,
# before searching.
picker_search() {
  local X; X=$(dump)
  echo "$X" | grep -q 'content-desc="Clear query"' && { tap 'content-desc="Clear query"'; sleep 1; adb -s "$S" shell input keyevent KEYCODE_BACK; sleep 1; X=$(dump); }
  # Three pickers seen. The Pixel's (Android 17) Recent view has "Search this device", which
  # searches everything. The Redmi's (Android 16) opens at Downloads, whose search covers Download
  # and its folders. Either can reopen inside a folder, where a search covers that folder only:
  # then the roots list's Downloads first.
  if echo "$X" | grep -q 'text="Search this device"'; then tap 'text="Search this device"'; sleep 1; return; fi
  if ! echo "$X" | grep -q 'text="Downloads"'; then
    tap 'content-desc="Show roots"'; sleep 2
    tap 'content-desc="Downloads"' || tap_any 'text="Downloads"' 'text="Download"' >/dev/null; sleep 2; X=$(dump)
    if echo "$X" | grep -q 'text="Search this device"'; then tap 'text="Search this device"'; sleep 1; return; fi
  fi
  tap 'content-desc="Search"'; sleep 1; }
# swipe_up: scrolls the screen's content up by about 40% of its height; screens differ (the Redmi 4
# is 1280 pixels tall, so a swipe from y=1800 never touched it).
# Three quarters of the way across: the Settings panel slides in from the end and is 320 dp wide,
# so on the Pixel 7 Pro (1440 px at 560 dpi) it starts at x=320, and a swipe left of that lands on
# the scrim, which closes the panel.
swipe_up() {
  local wh w h; wh=$(adb -s "$S" shell wm size | grep -oE '[0-9]+x[0-9]+' | tail -1); w=${wh%x*}; h=${wh#*x}
  adb -s "$S" shell input swipe $((w * 3 / 4)) $((h * 7 / 10)) $((w * 3 / 4)) $((h * 3 / 10)) 300; }
# tap_scroll <pattern>: taps it, scrolling down up to 10 times until it is on screen (a folder of
# many cm-* fixtures runs past a 1280-pixel screen).
tap_scroll() { local i; for i in $(seq 0 10); do tap "$1" && return 0; swipe_up; sleep 1; done; return 1; }
# choose: taps Choose a file. A VeraCrypt case leaves its form scrolled down with More options open,
# and the button above the screen: then the form is swiped back down to it first.
swipe_down() {
  local wh w h; wh=$(adb -s "$S" shell wm size | grep -oE '[0-9]+x[0-9]+' | tail -1); w=${wh%x*}; h=${wh#*x}
  adb -s "$S" shell input swipe $((w * 3 / 4)) $((h * 3 / 10)) $((w * 3 / 4)) $((h * 7 / 10)) 300; }
choose() { local i; for i in 0 1 2 3 4 5; do tap 'content-desc="choose_file"' && return 0; swipe_down; sleep 1; done; return 1; }
# media_scan <folder in Download>: asks the media store to index the folder's files (not its
# subfolders' contents; the picker needs only the file a case chooses, at the top).
media_scan() {
  local f; for f in $(adb -s "$S" shell "ls /sdcard/Download/$1" | tr -d '\r'); do
    adb -s "$S" shell am broadcast -a android.intent.action.MEDIA_SCANNER_SCAN_FILE -d "file:///sdcard/Download/$1/$f" >/dev/null 2>&1
  done; }
pick() {
  choose || return 1; sleep 4
  picker_search
  adb -s "$S" shell input text "${1%.*}"; adb -s "$S" shell input keyevent KEYCODE_ENTER; sleep 4
  tap "text=\"$1\"" || return 1; sleep 3
  on_screen "text=\"File: $1\""; }
# unlock <password> [pim]: prints "opened <id>" or "message: <text>".
# clear_field: empties the focused field (end of text, then 64 deletes); the form keeps what was
# typed after a refused unlock, and typing after it made the next case's password wrong.
clear_field() { adb -s "$S" shell input keyevent KEYCODE_MOVE_END; adb -s "$S" shell input keyevent $(printf '67 %.0s' $(seq 64)); }
# await_result <seconds>: after Unlock, prints "message: <text>" (refused) or "opened <id>" when the
# Open containers panel slides in, as the app does after an open. Not "the chosen file is gone": on
# the Redmi 4's 1280-pixel screen, with More options open, that line is scrolled off while the form
# waits, and a refusal read as "opened ". The message itself is drawn below the Unlock button, so on
# that screen it can be off the bottom too: every 5 s without a result the form scrolls down.
await_result() {
  local X i; for i in $(seq 1 "$1"); do sleep 1; X=$(dump)
    echo "$X" | grep -q 'content-desc="message"' && break
    echo "$X" | grep -q 'content-desc="close_open_containers"' && break
    [ $((i % 5)) = 0 ] && swipe_up; done
  if echo "$X" | grep -q 'content-desc="message"'; then
    echo "message: $(echo "$X" | grep -oE 'text="[^"]*"[^>]*content-desc="message"' | sed -E 's/text="([^"]*)".*/\1/')"
  elif echo "$X" | grep -q 'content-desc="close_open_containers"'; then echo "opened $(open_ids | tail -1)"
  else echo "no message and no open after $1 s"; fi; }
unlock() {
  tap 'content-desc="password"'; sleep 1; clear_field; [ -n "$1" ] && adb -s "$S" shell input text "$1"; adb -s "$S" shell input keyevent KEYCODE_BACK; sleep 1
  # LUKS, ZIP and AES Crypt have no PIM field. A BACK with no keyboard up leaves the screen.
  if on_screen 'content-desc="pim"'; then
    tap 'content-desc="pim"'; sleep 1; clear_field
    [ -n "${2:-}" ] && adb -s "$S" shell input text "$2"
    adb -s "$S" shell input keyevent KEYCODE_BACK; sleep 1
  fi
  tap 'content-desc="unlock"' || return 1
  await_result 120; }
# The open containers are in the panel behind the top bar's icon, as OTG Master's drives are.
# A mount opens the panel by itself, as OTG Master's slider does; tapping the icon then would hit the scrim.
panel_open() { cm_front; on_screen 'content-desc="close_open_containers"' || tap 'content-desc="open_containers"'; sleep 1; }
panel_close() { tap 'content-desc="close_open_containers"'; sleep 1; }
open_ids() { panel_open; dump | grep -oE 'content-desc="open_[0-9a-f]+"' | grep -v 'open_containers' | sed -E 's/.*open_([0-9a-f]+)"/\1/'; panel_close; }
lock_all() { panel_open; on_screen 'content-desc="lock_all"' && tap 'content-desc="lock_all"'; sleep 3; panel_close; }
probe() { # probe <cmd> <extras...>: run saf-probe and print its result JSON on one line
  local cmd=$1; shift
  adb -s "$S" shell "rm -f $F/result-$cmd.json; am start -W -f 0x18080000 -n app.fayaz.safprobe/.ProbeActivity --es cmd $cmd $*" >/dev/null
  local i; for i in $(seq 1 30); do adb -s "$S" shell "test -f $F/result-$cmd.json" && break; sleep 1; done
  adb -s "$S" shell cat $F/result-$cmd.json 2>/dev/null | tr -d '\n' | tr -s ' '; }
# grant <id>: saf-probe takes a picker grant on the container's root; prints the tree URI.
grant() {
  adb -s "$S" shell "rm -f $F/result-grant.json; am start -W -f 0x18080000 -n app.fayaz.safprobe/.ProbeActivity --es cmd grant --es initial 'content://$CM.documents/document/$1%3A%2F'" >/dev/null; sleep 5
  tap_any 'text="Use this folder"' 'text="USE THIS FOLDER"' || return 1; sleep 2
  tap_any 'text="Allow"' 'text="ALLOW"' || return 1; sleep 3
  adb -s "$S" shell cat $F/result-grant.json | grep -oE '"tree": "[^"]*"' | sed -E 's/"tree": "(.*)"/\1/; s#\\/#/#g'; }
read_sha() { probe read --es tree "'$1'" --es path "'$2'" | grep -oE '"sha256": "[0-9a-f]+"|"error": "[^"]*"' | head -1; }
# view_file <file name> <mime>: Open with, as a Files app does it. saf-probe asks the picker for the
# file and hands it to Container Master with ACTION_VIEW, the MIME type and a read grant.
view_file() {
  adb -s "$S" shell "rm -f $F/result-view.json; am start -W -f 0x18080000 -n app.fayaz.safprobe/.ProbeActivity --es cmd view --es pkg $CM --es mime '$2'" >/dev/null; sleep 4
  picker_search
  adb -s "$S" shell input text "${1%.*}"; adb -s "$S" shell input keyevent KEYCODE_ENTER; sleep 4
  tap "text=\"$1\"" || return 1; sleep 4
  adb -s "$S" shell cat $F/result-view.json 2>/dev/null | grep -q '"viewed"'; }
# grant_rw <id>: as grant, with write access, for the write cases.
grant_rw() {
  adb -s "$S" shell "rm -f $F/result-grant.json; am start -W -f 0x18080000 -n app.fayaz.safprobe/.ProbeActivity --es cmd grant --ez write true --es initial 'content://$CM.documents/document/$1%3A%2F'" >/dev/null; sleep 5
  tap_any 'text="Use this folder"' 'text="USE THIS FOLDER"' || return 1; sleep 2
  tap_any 'text="Allow"' 'text="ALLOW"' || return 1; sleep 3
  adb -s "$S" shell cat $F/result-grant.json | grep -oE '"tree": "[^"]*"' | sed -E 's/"tree": "(.*)"/\1/; s#\\/#/#g'; }
# Settings is a list of rows, each opening a dialog (as in OTG Master).
# setting_open <id>: Settings, then the row's dialog. setting_close: Close on the dialog, then Settings.
setting_open() { cm_front; tap 'content-desc="settings"'; sleep 1; tap "content-desc=\"settings_row_$1\"" || return 1; sleep 1; }
setting_close() { tap 'content-desc="settings_dialog_close"'; sleep 1; tap 'content-desc="close_settings"'; sleep 1; }
# set_read_only on|off: Settings, Read-only mode.
set_read_only() {
  setting_open read_only || return 1
  local on; dump | grep -oE '<node[^>]*content-desc="read_only_mode"[^>]*' | grep -q 'checked="true"' && on=on || on=off
  [ "$on" = "$1" ] || tap 'content-desc="read_only_mode"'; sleep 1
  setting_close; }
# pick_folder <folder> <file>: a backup is opened by choosing a file in it (Choose a file, then
# Downloads, <folder>, <file>). The app then opens the folder picker at that folder, or at Download
# when the file's ID does not say which folder: use the folder and allow access.
pick_folder() {
  choose || return 1; sleep 4
  # The file picker opens at Downloads, or wherever it was last (Recent on the Pixel, a drive's
  # folder after otg_drive, the folder itself after the same case): unless <folder> is on screen,
  # as an entry or as the open folder's title, the Downloads root from the roots list. <file>
  # alone proves nothing: mac_samples' second bundle reopened inside the first, whose Info.plist
  # matched. The roots list is drawn after the folder it covers, so its Downloads is the last on
  # screen; the first can be the folder's own title.
  local X; X=$(dump)
  if ! echo "$X" | grep -q "text=\"$1\""; then
    tap 'content-desc="Show roots"'; sleep 2
    tap 'content-desc="Downloads"' || tap_last 'text="Downloads"' || tap_last 'text="Download"' || return 1; sleep 3
  fi
  # List view: in grid view the Redmi's names are tiles too small to tap. Each step is given time:
  # the Redmi (2 GB) takes seconds to open a folder, and sometimes ignores a tap.
  tap 'content-desc="List [Vv]iew"' >/dev/null 2>&1 && sleep 2
  local n w; for n in 1 2 3; do
    on_screen "text=\"$2\"" && break
    tap_scroll "text=\"$1\"" || return 1
    for w in 1 2 3 4; do sleep 2; on_screen "text=\"$2\"" && break 2; done
  done
  tap_scroll "text=\"$2\"" || return 1; sleep 5
  # The folder picker starts in the folder when the file's document ID names it, and in Download
  # when it does not (the Downloads root's msf: IDs): then the folder is one tap further. Inside
  # it, its files show, greyed.
  on_screen "text=\"$2\"" || { tap_scroll "text=\"$1\"" || return 1; sleep 4; }
  tap_any 'text="Use this folder"' 'text="USE THIS FOLDER"' || return 1; sleep 2
  tap_any 'text="Allow"' 'text="ALLOW"' || return 1; sleep 4
  on_screen "text=\"File: $1\""; }
