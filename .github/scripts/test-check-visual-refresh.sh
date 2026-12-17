#!/usr/bin/env bash
# Unit test of the size check (DES-002 D-10): fixture distributions just below and just above 110% of a baseline.
set -uo pipefail
cd "$(dirname "$0")" || exit 1
tmp="$(mktemp -d)"; trap 'rm -rf "$tmp"' EXIT
fail=0
expect() { # <expected exit> <label> <command...>
  local want="$1" label="$2"; shift 2
  local out got; out="$("$@" 2>&1)"; got=$?
  if [ "$got" != "$want" ]; then echo "FAIL: $label: exit $got (want $want): $out"; fail=1; else echo "ok: $label"; fi
}
mkdir -p "$tmp/a/sub" "$tmp/b/sub" "$tmp/c/sub"
echo 1000 > "$tmp/baseline.txt"
head -c 600 /dev/zero > "$tmp/a/x.bin"; head -c 500 /dev/zero > "$tmp/a/sub/y.bin"   # 1100 = exactly 110%
head -c 600 /dev/zero > "$tmp/b/x.bin"; head -c 501 /dev/zero > "$tmp/b/sub/y.bin"   # 1101 = just above
head -c 900 /dev/zero > "$tmp/c/x.bin"                                                # below the baseline
expect 0 "exactly 110% passes" ./check-visual-refresh.sh size "$tmp/a" "$tmp/baseline.txt"
expect 1 "just above 110% fails" ./check-visual-refresh.sh size "$tmp/b" "$tmp/baseline.txt"
expect 0 "below the baseline passes" ./check-visual-refresh.sh size "$tmp/c" "$tmp/baseline.txt"
expect 1 "missing distribution fails" ./check-visual-refresh.sh size "$tmp/none" "$tmp/baseline.txt"
echo abc > "$tmp/bad.txt"
expect 1 "bad baseline fails" ./check-visual-refresh.sh size "$tmp/a" "$tmp/bad.txt"

# colours (PLAN-002/TASK-14): a screen file with Color(0xFF123456) fails with 1; a source without literals finds 0;
# a literal under ui/theme/ is allowed.
kt="app/src/commonMain/kotlin/io/github/tbgardner/fitness/app/ui"
mkdir -p "$tmp/lit/$kt" "$tmp/clean/$kt/theme"
printf 'val fixtureColour = Color(0xFF123456)\n' > "$tmp/lit/$kt/Fixture.kt"
printf 'val ok = 1\n' > "$tmp/clean/$kt/Screen.kt"
printf 'val themed = Color(0xFF123456)\n' > "$tmp/clean/$kt/theme/Theme.kt"
expect 1 "a colour literal fails the colour check" ./check-visual-refresh.sh colours "$tmp/lit"
case "$(./check-visual-refresh.sh colours "$tmp/lit" 2>&1)" in *"1 colour values"*) echo "ok: it finds 1" ;; *) echo "FAIL: count"; fail=1 ;; esac
expect 0 "a source without literals finds 0" ./check-visual-refresh.sh colours "$tmp/clean"

# theme: the committed files equal a fresh generation; a changed colour or a stale Theme.kt fails.
t="$tmp/theme"; mkdir -p "$t/sdlc/artifacts/visual-refresh" "$t/app/src/wasmJsMain/resources"
cp ../../sdlc/artifacts/visual-refresh/UXD-002-theme.yaml "$t/sdlc/artifacts/visual-refresh/"
cp ../../app/src/wasmJsMain/resources/index.html "$t/app/src/wasmJsMain/resources/"
python3 ./generate-theme.py --root "$t" > /dev/null
expect 0 "fresh generation passes the theme check" ./check-visual-refresh.sh theme "$t"
python3 ./generate-theme.py --root "$t" > /dev/null
expect 0 "generation is idempotent" ./check-visual-refresh.sh theme "$t"
echo '// edit' >> "$t/app/src/commonMain/kotlin/io/github/tbgardner/fitness/app/ui/theme/Theme.kt"
expect 1 "a hand-edited Theme.kt fails" ./check-visual-refresh.sh theme "$t"
python3 ./generate-theme.py --root "$t" > /dev/null
cp "$t/sdlc/artifacts/visual-refresh/UXD-002-theme.yaml" "$tmp/theme.orig"
sed -i.bak 's/"#C8F03C"/"#C8F03D"/' "$t/sdlc/artifacts/visual-refresh/UXD-002-theme.yaml"
expect 1 "a changed colour in the theme file, not regenerated, fails" ./check-visual-refresh.sh theme "$t"
cp "$tmp/theme.orig" "$t/sdlc/artifacts/visual-refresh/UXD-002-theme.yaml"
sed -i.bak 's/#0E1013; color-scheme/#FFFFFF; color-scheme/' "$t/app/src/wasmJsMain/resources/index.html"
expect 1 "a web background that differs from the theme fails" ./check-visual-refresh.sh theme "$t"

# ids (PLAN-002/TASK-15): the repository's own ids equal the record; a changed applicationId or bundle id fails.
expect 0 "the recorded store ids hold" ./check-visual-refresh.sh ids
i="$tmp/ids"; mkdir -p "$i/app" "$i/iosApp/iosApp.xcodeproj"
cp ../../app/build.gradle.kts "$i/app/"; cp ../../iosApp/iosApp.xcodeproj/project.pbxproj "$i/iosApp/iosApp.xcodeproj/"
expect 0 "a copy of the project files passes" ./check-visual-refresh.sh ids "$i" "$PWD/../store-ids.txt"
sed -i.bak 's/io.github.tbgardner.fitness"/io.github.tbgardner.liftbook"/' "$i/app/build.gradle.kts"
expect 1 "a changed Android applicationId fails" ./check-visual-refresh.sh ids "$i" "$PWD/../store-ids.txt"
cp ../../app/build.gradle.kts "$i/app/"
sed -i.bak 's/PRODUCT_BUNDLE_IDENTIFIER = io.github.tbgardner.fitness;/PRODUCT_BUNDLE_IDENTIFIER = io.github.tbgardner.liftbook;/' "$i/iosApp/iosApp.xcodeproj/project.pbxproj"
expect 1 "a changed iOS bundle id fails" ./check-visual-refresh.sh ids "$i" "$PWD/../store-ids.txt"
exit "$fail"
