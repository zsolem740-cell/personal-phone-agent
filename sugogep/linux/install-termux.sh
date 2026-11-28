#!/data/data/com.termux/files/usr/bin/bash
# Sugogep: Linux-asztal (XFCE) telepitese Termux + Termux:X11 alatt, root nelkul.
set -e

echo "== 1/5 Csomagok frissitese =="
export DEBIAN_FRONTEND=noninteractive
APT_OPTS="-o Dpkg::Options::=--force-confold -o Dpkg::Options::=--force-confdef"
dpkg --configure -a --force-confold </dev/null 2>/dev/null || true
apt-get update -y
apt-get upgrade -y $APT_OPTS
apt-get install -y $APT_OPTS x11-repo

echo "== 2/5 Alap csomagok =="
apt-get install -y $APT_OPTS termux-x11-nightly xfce4 xfce4-terminal pulseaudio dbus

echo "== 3/5 Opcionalis csomagok (ami nincs, kimarad) =="
for p in xfce4-whiskermenu-plugin mousepad thunar firefox git wget; do
  apt-get install -y $APT_OPTS "$p" || echo "kihagyva: $p"
done

echo "== 4/5 Windows-szeru tema (ha letoltheto) =="
mkdir -p "$HOME/.themes" "$HOME/.icons"
git clone --depth 1 https://github.com/B00merang-Project/Windows-10 "$HOME/.themes/Windows-10" 2>/dev/null || echo "tema kihagyva"
git clone --depth 1 https://github.com/B00merang-Artwork/Windows-10 "$HOME/.icons/Windows-10" 2>/dev/null || echo "ikonok kihagyva"

echo "== 5/5 Inditoscript es Sugogep-kapcsolat =="
mkdir -p "$HOME/.termux"
grep -q '^allow-external-apps' "$HOME/.termux/termux.properties" 2>/dev/null || \
  echo "allow-external-apps = true" >> "$HOME/.termux/termux.properties"
termux-reload-settings || true

cat > "$HOME/start-linux.sh" <<'EOS'
#!/data/data/com.termux/files/usr/bin/bash
pkill -f "termux.x11" 2>/dev/null
pulseaudio --start --exit-idle-time=-1 \
  --load="module-native-protocol-tcp auth-ip-acl=127.0.0.1 auth-anonymous=1" 2>/dev/null
export XDG_RUNTIME_DIR="${TMPDIR}"
termux-x11 :0 >/dev/null 2>&1 &
sleep 3
am start --user 0 -n com.termux.x11/com.termux.x11.MainActivity >/dev/null 2>&1
export DISPLAY=:0
export PULSE_SERVER=127.0.0.1
exec dbus-launch --exit-with-session startxfce4
EOS
chmod +x "$HOME/start-linux.sh"

echo
echo "KESZ. Inditas: ./start-linux.sh  (vagy a Sugogep Suga fulen a Linux Inditas gomb)"
echo "Windows kinezet: Beallitasok > Megjelenes > Stilus: Windows-10, Ikonok: Windows-10"
