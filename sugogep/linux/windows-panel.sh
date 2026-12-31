#!/data/data/com.termux/files/usr/bin/bash
# Windows-szeru tálca az XFCE-hez: alul, magas, Start-menuvel. Visszaallitas: ./windows-panel.sh --undo
export DISPLAY="${DISPLAY:-:0}"
CFG="$HOME/.config/xfce4/xfconf/xfce-perchannel-xml/xfce4-panel.xml"
BAK="$HOME/xfce4-panel.backup.xml"

if [ "$1" = "--undo" ]; then
  [ -f "$BAK" ] && cp "$BAK" "$CFG" && xfce4-panel -q; sleep 1; (xfce4-panel >/dev/null 2>&1 &)
  echo "Visszaallitva."; exit 0
fi

[ -f "$CFG" ] && cp "$CFG" "$BAK"
q() { xfconf-query -c xfce4-panel "$@"; }

# 1. panel alulra, teljes szelesseg, magas
q -p /panels/panel-1/position -n -t string -s "p=10;x=0;y=0" 2>/dev/null || q -p /panels/panel-1/position -s "p=10;x=0;y=0"
q -p /panels/panel-1/length -n -t double -s 100 2>/dev/null || q -p /panels/panel-1/length -s 100
q -p /panels/panel-1/length-adjust -n -t bool -s true 2>/dev/null || true
q -p /panels/panel-1/size -n -t uint -s 40 2>/dev/null || q -p /panels/panel-1/size -s 40
q -p /panels/panel-1/position-locked -n -t bool -s true 2>/dev/null || true

# 2. Start-menu (whisker), ha telepitve van
if [ -f "$PREFIX/lib/xfce4/panel/plugins/libwhiskermenu.so" ]; then
  q -p /plugins/plugin-1 -s whiskermenu
fi

# 3. csak az 1. panel maradjon (a kis ikonsor lent megszunik)
q -p /panels -a -t int -s 1 -n 2>/dev/null || q -p /panels -a -t int -s 1

# 4. ujrainditas
xfce4-panel -r >/dev/null 2>&1 &
echo "Kesz. Ha rossz lett: ./windows-panel.sh --undo"
