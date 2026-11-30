#!/usr/bin/env bash
set -euo pipefail
ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
source "$ROOT/config/tts_workflow.conf"
TTS_SAVES_DIR="${TTS_SAVES_DIR/#\~/$HOME}"
BACKUP_DIR="$ROOT/output/backups"
mkdir -p "$BACKUP_DIR" "$ROOT/output"
case "${1:-}" in
 pack)
   # Keep the default diagnostic snapshot small. Asset selections are additive.
   pack_usage() {
     cat <<'EOF'
Usage: ./scripts/pack.sh [OPTIONS]

Default (no options):
  README.md, scripts/, tools/, config/; six generated component directories
  (vp_tray, wisp_butterfly_tray, token_tray, dice_trays, player_box, game_box);
  assets/trays/, assets/card_data/ and assets/files.txt (whole-asset file inventory);
  the published TTS save, or the staged save if unavailable, under source/.
  Missing optional default directories/files are skipped.

Options:
  --all-assets       Include the entire assets/ tree instead of the default subset.
  --asset PATH       Add one asset file or directory recursively; repeat as needed.
                     PATH is relative to assets/, or starts with assets/.
                     Quote filenames containing spaces or shell metacharacters.
  --include-docs     Also include the entire docs/ directory (e.g. rulebook PDFs).
  -h, --help         Show this help.

Examples:
  ./scripts/pack.sh
  ./scripts/pack.sh --asset tokens --asset plants/roots
  ./scripts/pack.sh --asset 'assets/tokens/Token_Growth_Pop_5.png'
  ./scripts/pack.sh --all-assets --include-docs

--all-assets and --asset cannot be combined. Explicit missing paths are errors.
The default excludes all other assets, docs/, other generated/source files,
output/ (except the selected save fallback), .git/ and other project files.
This is a sharing snapshot, not a complete project backup.
The archive and its exact tar member listing (.contents.txt) are written to
output/ and copied to ~/Downloads. The selected save is also backed up locally.
No live TTS save is modified. Asset symlinks are not dereferenced in copied trees.
EOF
   }
   shift
   all_assets=false
   include_docs=false
   asset_paths=()
   pack_error() { echo "ERROR: $*" >&2; echo "See ./scripts/pack.sh --help" >&2; exit 2; }
   while (($#)); do
     case "$1" in
       --all-assets) all_assets=true; shift ;;
       --include-docs) include_docs=true; shift ;;
       --asset)
         (($# >= 2)) && [[ -n "$2" && "$2" != --* ]] || pack_error "--asset requires a path"
         asset_paths+=("$2"); shift 2 ;;
       -h|--help) pack_usage; exit 0 ;;
       *) pack_error "Unknown pack option: $1" ;;
     esac
   done
   if $all_assets && ((${#asset_paths[@]})); then
     pack_error "Use either --all-assets or --asset, not both"
   fi
   cd "$ROOT"
   if $all_assets && [[ ! -d assets ]]; then pack_error "Missing assets/ directory"; fi
   if $include_docs && [[ ! -d docs ]]; then pack_error "Missing docs/ directory"; fi
   # Resolve explicitly requested paths before creating an archive. Reject traversal
   # and symlink components so a request cannot accidentally copy outside assets/.
   selected=()
   for path in "${asset_paths[@]}"; do
     path="${path#./}"
     path="${path#assets/}"
     [[ -n "$path" && "$path" != /* && "/$path/" != *'/../'* ]] || pack_error "Invalid asset path: $path"
     expected="$(realpath -ms -- "$ROOT/assets/$path")"
     [[ "$expected" == "$ROOT/assets/"* ]] || pack_error "Select a file or subdirectory of assets/ (or use --all-assets)"
     actual="$(realpath -e -- "$ROOT/assets/$path" 2>/dev/null)" || pack_error "Asset not found: $path"
     [[ "$actual" == "$expected" ]] || pack_error "Symlink components are not supported in explicit asset paths: $path"
     [[ -f "$actual" || -d "$actual" ]] || pack_error "Not a regular file or directory: $path"
     selected+=("${expected#"$ROOT/assets/"}")
   done

   now="$(date +%Y%m%d-%H%M%S)"
   # Keep rapid successive packs separate, even if started in the same second.
   base="$now"; suffix=0
   while [[ -e "$ROOT/output/leaf-tts-pack-${now}.tgz" || -e "$BACKUP_DIR/TS_Save_${now}.json" ]]; do
     suffix=$((suffix + 1)); now="$base-$suffix"
   done
   tmp="$(mktemp -d)"; trap 'rm -rf "$tmp"' EXIT
   mkdir -p "$tmp/leaf-tts/source" "$tmp/leaf-tts/assets"
   if $all_assets; then
     echo "Asset mode: ALL assets/"
     cp -a assets/. "$tmp/leaf-tts/assets/"
   else
     echo "Asset mode: default subset (trays + card_data)"
     [[ ! -d assets/trays ]] || cp -a assets/trays "$tmp/leaf-tts/assets/"
     [[ ! -d assets/card_data ]] || cp -a assets/card_data "$tmp/leaf-tts/assets/"
     for path in "${selected[@]}"; do
       echo "Additional asset: assets/$path"
       mkdir -p "$tmp/leaf-tts/assets/$(dirname -- "$path")"
       cp -a -- "assets/$path" "$tmp/leaf-tts/assets/$(dirname -- "$path")/"
     done
   fi
   # This generated inventory lists all source asset files, not just packed ones.
   # Replace any previously copied inventory (without following a symlink).
   if [[ -d assets ]]; then
     rm -f -- "$tmp/leaf-tts/assets/files.txt"
     find assets -type f | LC_ALL=C sort > "$tmp/leaf-tts/assets/files.txt"
   fi
   if $include_docs; then
     echo "Including docs/"
     cp -a docs "$tmp/leaf-tts/"
   fi
   [[ ! -f README.md ]] || cp README.md "$tmp/leaf-tts/README.md"
   for dir in scripts tools config generated/vp_tray generated/wisp_butterfly_tray generated/token_tray generated/dice_trays generated/player_box generated/game_box; do
     if [[ -d "$dir" ]]; then mkdir -p "$tmp/leaf-tts/$(dirname "$dir")"; cp -a "$dir" "$tmp/leaf-tts/$dir"; fi
   done
   # The live working TTS save has precedence, then local output fallback.
   save=""
   for candidate in "$TTS_SAVES_DIR/$TTS_SAVE_NAME" "$ROOT/output/$TTS_SAVE_NAME"; do
     if [[ -f "$candidate" ]]; then save="$candidate"; break; fi
   done
   if [[ -z "$save" ]]; then
      echo "ERROR: No $TTS_SAVE_NAME in TTS saves or output. Export/name the active save first." >&2; exit 2
   fi
   echo "Save selected: $save"
   cp "$save" "$tmp/leaf-tts/source/$TTS_SAVE_NAME"
   cp "$save" "$BACKUP_DIR/TS_Save_${now}.json"
   archive="$ROOT/output/leaf-tts-pack-${now}.tgz"
   tar -czf "$archive" -C "$tmp" leaf-tts
   contents="${archive%.tgz}.contents.txt"
   tar -tzf "$archive" > "$contents"
   mkdir -p "$HOME/Downloads"
   cp "$archive" "$contents" "$HOME/Downloads/"
   echo "Pack created: $archive"
   echo "Pack copied to: $HOME/Downloads/$(basename "$archive")"
   echo "Contents listing: $HOME/Downloads/$(basename "$contents")"
   echo "Compressed archive size: $(stat -c %s -- "$archive") bytes"
   echo "Backup created: $BACKUP_DIR/TS_Save_${now}.json"
   ;;
 unpack)
   archive="${2:?Usage: scripts/unpack.sh path/to/patch.zip-or-tgz}"
   [[ -f "$archive" ]] || { echo "No such archive: $archive" >&2; exit 2; }
   stamp="$(date +%Y%m%d-%H%M%S)"
   mkdir -p "$BACKUP_DIR" "$ROOT/output/unpack-backups"
   backup="$ROOT/output/unpack-backups/$stamp"
   mkdir -p "$backup"
   # Never blindly overlay an unknown/untrusted archive. Validate all paths.
   python3 "$ROOT/scripts/safe_unpack.py" "$archive" "$ROOT" "$backup"
   echo "Files installed. Replaced-file backups (if any): $backup"
   echo "Live TTS save was NOT changed. Run scripts/publish.sh after reviewing."
   ;;
 publish)
   candidate="${2:-$ROOT/output/$TTS_SAVE_NAME}"
   [[ -f "$candidate" ]] || { echo "Missing save: $candidate" >&2; exit 2; }
   mkdir -p "$TTS_SAVES_DIR"
   target="$TTS_SAVES_DIR/$TTS_SAVE_NAME"
   now="$(date +%Y%m%d-%H%M%S)"
   if [[ -f "$target" ]]; then cp "$target" "$BACKUP_DIR/TS_Save_pre_publish_${now}.json"; fi
   tmp="$(mktemp "$TTS_SAVES_DIR/.publish-XXXXXX.json")"
   trap 'rm -f "$tmp" "$tmp.named"' EXIT
   cp "$candidate" "$tmp"
   python3 "$ROOT/scripts/apply_flex_table.py" --save "$tmp"
   python3 "$ROOT/scripts/validate_card_save.py" "$tmp" --config "$ROOT/config/card_catalog_effects.json"
   # SaveName is derived from the revision of the rulebook inside the Sack.
   python3 "$ROOT/scripts/name_local_save.py" "$tmp" "$tmp.named"
   mv "$tmp.named" "$tmp"
   mv "$tmp" "$target"
   echo "Published: $target"
   echo "Old working save (if any) backed up in: $BACKUP_DIR"
   echo "Open TTS and load '$TTS_SAVE_NAME' from your Generated saves folder."
   ;;
 *) echo "Usage: $0 {pack|unpack ARCHIVE|publish [SAVE.json]}" >&2; exit 2;;
esac
