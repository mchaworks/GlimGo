#!/data/data/com.termux/files/usr/bin/bash
# GoPush: kirim zip project ke GitHub, Actions yang build + bikin Release.
set -euo pipefail
DIR=/storage/emulated/0/gopush; USED="$DIR/terpakai"
die() { echo "✗ $*" >&2; exit 1; }
ask() { read -rp "$1 (y/n) " a; [[ $a == [yY] ]]; }

[[ -r /storage/emulated/0 ]] || die "Belum ada akses penyimpanan. Jalankan: termux-setup-storage"
for p in git gh unzip; do command -v $p >/dev/null || pkg install -y $p; done
if [[ ! -d $DIR ]]; then ask "Folder gopush belum ada. Buat?" || exit 0; fi
mkdir -p "$USED"

shopt -s nullglob; zips=("$DIR"/*.zip)
((${#zips[@]})) || die "Taruh zip yang mau di-push ke $DIR, lalu jalankan lagi."
echo "Pilih zip:"; select ZIP in "${zips[@]}"; do [[ -n $ZIP ]] && break; done

gh auth status >/dev/null 2>&1 || gh auth login -s workflow
gh auth setup-git
[[ -f $DIR/repo.txt ]] || { read -rp "Repo GitHub (contoh: namakamu/GlimGo): " r; echo "$r" > "$DIR/repo.txt"; }
REPO=$(<"$DIR/repo.txt")
if ! gh repo view "$REPO" >/dev/null 2>&1; then
  ask "Repo $REPO belum ada. Buat (publik, supaya updater bisa baca)?" || exit 0
  gh repo create "$REPO" --public
fi

TMP=$(mktemp -d "$HOME/.gopush.XXXXXX"); trap 'rm -rf "$TMP"' EXIT
git clone -q "https://github.com/$REPO.git" "$TMP/repo"
echo "Versi terakhir: $(gh release view -R "$REPO" --json tagName -q .tagName 2>/dev/null || echo belum ada)"
echo "Format: vMAJOR.MINOR.PATCH (angka 0-99)  contoh: v1.0.0, v1.0.1, v1.1.0"
while :; do
  read -rp "Versi baru: " VER
  [[ $VER =~ ^v[0-9]{1,2}\.[0-9]{1,2}\.[0-9]{1,2}$ ]] || { echo "Format salah."; continue; }
  gh release view "$VER" -R "$REPO" >/dev/null 2>&1 && { echo "$VER sudah dipakai."; continue; }
  break
done
read -rp "Catatan perubahan: " NOTE

unzip -q "$ZIP" -d "$TMP/zip"
GRADLE=$(find "$TMP/zip" -name 'settings.gradle*' -print -quit)
[[ -n $GRADLE ]] || die "Zip ini bukan project Android (settings.gradle tidak ada)."
cd "$TMP/repo"
find . -mindepth 1 -maxdepth 1 ! -name .git -exec rm -rf {} +
cp -a "$(dirname "$GRADLE")"/. .
echo "$VER" > version.txt
git config user.name >/dev/null || git config user.name "$(gh api user -q .login)"
git config user.email >/dev/null || git config user.email "$(gh api user -q .login)@users.noreply.github.com"
git add -A; git add -f version.txt app/debug.keystore
git status --short | head -30
ask "Push $VER ke $REPO? (isi repo diganti isi zip)" || exit 0
git commit -q --allow-empty -m "$VER: ${NOTE:-update}"
git push -q origin HEAD
mv "$ZIP" "$USED/$VER-$(basename "$ZIP")"
echo "✓ Terkirim. Pantau build: https://github.com/$REPO/actions"
