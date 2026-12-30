#!/data/data/com.termux/files/usr/bin/bash
# gpush: kirim zip GlimGo ke GitHub, Actions yang build APK + bikin Release.
set -euo pipefail

ROOT=${GPUSH_ROOT:-/storage/emulated/0}
DIR="$ROOT/gpush"
USED="$DIR/terpakai"
WORK="$HOME/GlimGo"   # folder repo di Termux

if [[ -t 1 ]]; then G=$'\e[32m' R=$'\e[31m' Y=$'\e[33m' B=$'\e[1m' N=$'\e[0m'; else G= R= Y= B= N=; fi
ok()   { echo "${G}✓${N} $*"; }
warn() { echo "${Y}!${N} $*"; }
die()  { echo "${R}✗ $*${N}" >&2; exit 1; }
ask()  { local a; read -rp "$1 (y/N) " a; [[ $a == [yY] ]]; }
code() { local a b c; IFS=. read -r a b c <<<"${1#v}"; echo $((10#$a * 10000 + 10#$b * 100 + 10#$c)); }

# ── 1. alat & penyimpanan ──
if [[ ! -w $ROOT ]]; then
  termux-setup-storage; sleep 3
  [[ -w $ROOT ]] || die "Belum ada akses penyimpanan. Izinkan dulu, lalu jalankan lagi."
fi
for p in git gh unzip; do command -v "$p" >/dev/null || pkg install -y "$p"; done
mkdir -p "$USED"

# ── 2. login & repo ──
gh auth status >/dev/null 2>&1 || gh auth login -s workflow
gh auth setup-git

REPO="mchaworks/GlimGo"   # dikunci, cuma buat GlimGo
if ! gh repo view "$REPO" >/dev/null 2>&1; then
  ask "Repo $REPO nggak ketemu. Buat baru (publik, supaya updater bisa baca)?" \
    || die "Cek login (gh auth status) dan koneksi internet."
  gh repo create "$REPO" --public
fi
ok "Repo: $REPO"

# ── 3. ambil zip terbaru ──
while true; do
  mapfile -t ZIPS < <(find "$DIR" -maxdepth 1 -type f -iname '*.zip' -printf '%T@ %p\n' | sort -rn | cut -d' ' -f2-)
  ((${#ZIPS[@]})) && break
  echo
  read -rp "Masukkan zip ke folder gpush di penyimpanan, lalu tekan Enter... " _
done
echo
echo "Zip ditemukan (terbaru di atas):"
for i in "${!ZIPS[@]}"; do
  echo "  $((i + 1))) $(basename "${ZIPS[$i]}")  [$(date -r "${ZIPS[$i]}" '+%d-%m-%Y %H:%M')]"
done
while true; do
  read -rp "Pilih nomor [Enter = 1, terbaru]: " n
  n=${n:-1}
  [[ $n =~ ^[1-9][0-9]*$ ]] && ((n <= ${#ZIPS[@]})) && break
  echo "Nomor nggak ada."
done
ZIP=${ZIPS[$((n - 1))]}

# ── 4. cek isi zip SEBELUM menyentuh repo ──
TMP=$(mktemp -d "$HOME/.gpush.XXXXXX")
trap 'rm -rf "$TMP"' EXIT
unzip -tq "$ZIP" >/dev/null || die "Zip rusak / belum selesai diunduh."
unzip -q "$ZIP" -d "$TMP/zip"
SETTINGS=$(find "$TMP/zip" -name 'settings.gradle*' | awk '{ print length, $0 }' | sort -n | head -1 | cut -d' ' -f2-)
[[ -n $SETTINGS ]] || die "Bukan project Android (settings.gradle nggak ada)."
SRC=$(dirname "$SETTINGS")
for f in app/build.gradle.kts app/src/main/AndroidManifest.xml app/debug.keystore .github/workflows/build.yml; do
  [[ -f $SRC/$f ]] || die "Zip nggak lengkap: $f hilang. Minta zip project PENUH."
done
ok "Zip lengkap: $(basename "$ZIP")"

# ── 5. versi ──
mkdir -p "$WORK"
cd "$WORK"
[[ -d .git ]] || git init -q
URL="https://github.com/$REPO.git"
git remote set-url origin "$URL" 2>/dev/null || git remote add origin "$URL"
BRANCH=$(git ls-remote --symref origin HEAD | awk '/^ref:/ { sub("refs/heads/", "", $2); print $2 }')
BRANCH=${BRANCH:-main}

# jangan hapus kerjaan lokal diam-diam
DIRTY=$(git status --porcelain | grep -vE ' (gpush\.sh)$' || true)
if [[ -n $DIRTY ]]; then
  warn "Ada file di $WORK yang belum ada di GitHub:"
  head -10 <<<"$DIRTY"
  ask "Buang dan ganti dengan isi zip?" || die "Dibatalkan. Amankan dulu filenya."
fi

# samakan folder lokal dengan GitHub (gpush.sh dibiarkan)
[[ ! -f gpush.sh ]] || cp gpush.sh "$TMP/gpush.sh"
if git ls-remote --exit-code --heads origin "$BRANCH" >/dev/null; then
  git fetch -q origin "$BRANCH"
  git checkout -q -f -B "$BRANCH" FETCH_HEAD
else
  git symbolic-ref HEAD "refs/heads/$BRANCH"
fi
[[ ! -f $TMP/gpush.sh ]] || cp "$TMP/gpush.sh" gpush.sh

LAST=$(gh release view -R "$REPO" --json tagName -q .tagName 2>/dev/null || true)
NEXT=v1.0.0
if [[ $LAST =~ ^v([0-9]+)\.([0-9]+)\.([0-9]+)$ ]]; then
  a=$((10#${BASH_REMATCH[1]})) b=$((10#${BASH_REMATCH[2]})) c=$((10#${BASH_REMATCH[3]} + 1))
  ((c > 99)) && { c=0; b=$((b + 1)); }
  ((b > 99)) && { b=0; a=$((a + 1)); }
  NEXT="v$a.$b.$c"
else
  LAST=
fi

echo
echo "Versi terakhir: ${B}${LAST:-belum ada}${N}"
OVERWRITE=
while true; do
  read -rp "Versi baru [Enter = $NEXT]: " VER
  VER=${VER:-$NEXT}
  VER=${VER#v}
  [[ $VER =~ ^[0-9]{1,2}\.[0-9]{1,2}(\.[0-9]{1,2})?$ ]] || { echo "Format salah. Contoh: 1.3.0 atau 1.3 (angka 0-99)"; continue; }
  [[ $VER == *.*.* ]] || VER="$VER.0"
  VER="v$VER"
  if gh release view "$VER" -R "$REPO" >/dev/null 2>&1; then
    ask "$VER sudah dirilis. Timpa?" || continue
    OVERWRITE=1
  elif [[ -n $LAST ]] && (($(code "$VER") < $(code "$LAST"))); then
    warn "$VER lebih rendah dari $LAST, HP yang sudah update nggak bisa pasang."
    ask "Tetap lanjut?" || continue
  fi
  break
done
read -rp "Catatan perubahan (1 baris): " NOTE

# ── 6. timpa isi repo & tampilkan perubahan ──
[[ ! -f gpush.sh ]] || rm -f "$SRC/gpush.sh"   # gpush.sh punyamu yang dipakai
rm -rf "$SRC/.git" "$SRC/build" "$SRC/.gradle" "$SRC/app/build"
find . -mindepth 1 -maxdepth 1 ! -name .git ! -name gpush.sh -exec rm -rf {} +
cp -a "$SRC"/. .
echo "$VER" > version.txt
git add -A
git add -f version.txt app/debug.keystore

count() { git diff --cached --no-renames --name-only --diff-filter="$1" | wc -l | tr -d ' '; }
DEL=$(count D)
echo
echo "Perubahan: ${G}$(count A) baru${N}, ${Y}$(count M) diubah${N}, ${R}$DEL dihapus${N}"
git diff --cached --no-renames --name-status | head -20
if ((DEL > 0)); then
  warn "File yang dihapus:"
  git diff --cached --no-renames --name-only --diff-filter=D | head -15 | sed 's/^/    /'
fi
echo
if ! ask "Push ${B}$VER${N} ke $REPO?"; then
  # balikin folder lokal seperti semula
  if git rev-parse -q --verify HEAD >/dev/null; then git reset -q --hard; git clean -qfd -e gpush.sh; fi
  die "Dibatalkan. Nggak ada yang berubah di GitHub."
fi

# ── 7. commit & push ──
if ! git config user.name >/dev/null || ! git config user.email >/dev/null; then
  U=$(gh api user -q .login)
  git config user.name "$U"
  git config user.email "$U@users.noreply.github.com"
fi
git commit -q --allow-empty -m "$VER: ${NOTE:-update}"
git push -q origin HEAD || die "Push gagal. Kalau soal 'workflow scope', jalankan: gh auth refresh -s workflow"
SHA=$(git rev-parse HEAD)
# hapus rilis lama setelah push sukses, jauh sebelum build baru selesai
[[ -z $OVERWRITE ]] || gh release delete "$VER" -R "$REPO" --yes --cleanup-tag
mv "$ZIP" "$USED/$VER-$(basename "$ZIP")"
ok "Terkirim."

# ── 8. pantau build ──
echo "Menunggu build mulai... (Ctrl+C aman, build tetap jalan di GitHub)"
RUN=
for _ in {1..12}; do
  sleep 5
  RUN=$(gh run list -R "$REPO" --commit "$SHA" --limit 1 --json databaseId -q '.[0].databaseId // empty' 2>/dev/null || true)
  [[ -n $RUN ]] && break
done
if [[ -z $RUN ]]; then
  warn "Build belum kelihatan. Cek: https://github.com/$REPO/actions"
  exit 0
fi
command -v termux-wake-lock >/dev/null && termux-wake-lock || true
trap 'rm -rf "$TMP"; command -v termux-wake-unlock >/dev/null && termux-wake-unlock || true' EXIT
if gh run watch "$RUN" -R "$REPO" --exit-status --interval 15; then
  echo
  ok "$VER jadi: https://github.com/$REPO/releases/tag/$VER"
else
  echo
  warn "Build gagal / pantauan putus. Log error:"
  gh run view "$RUN" -R "$REPO" --log-failed 2>/dev/null | tail -40 | tee "$DIR/error.log" || true
  die "Log disimpan di $DIR/error.log. Detail: https://github.com/$REPO/actions/runs/$RUN"
fi
