# contracts/

The approved design files the code builds from, copied out of the sdlc artifacts so that builds, scripts and tests never
read `sdlc/artifacts/` or `sdlc/archive/` (which lets `sdlc/run archive` move a released Brief's folder).

| File | Copy of | Read by |
|---|---|---|
| `openapi.yaml` | ARCH-001.openapi.yaml | backend and shared contract tests |
| `ARCH-004.openapi.yaml` | ARCH-004.openapi.yaml | the delta on `openapi.yaml` (ARCH-004 §6), read through `fitness.openapi.arch004` by the merged-document loader in backend and shared tests |
| `ARCH-005.openapi.yaml` | ARCH-005.openapi.yaml | the delta of ARCH-005 §6, merged last by the same loader (`fitness.openapi.arch005`) |
| `ARCH-006.openapi.yaml` | ARCH-006.openapi.yaml | the delta of ARCH-006 §6, merged last, after ARCH-005 (`fitness.openapi.arch006`) |
| `catalogue.yaml` | ARCH-001-catalogue.yaml | backend (bundled as a resource), integration acceptance tests |
| `theme.yaml` | UXD-004-theme.yaml | `.github/scripts/generate-theme.py`, `check-visual-refresh.sh theme`, `generate_icons.py`, infra acceptance test |

`sources.yaml` names each copy's source. `.github/scripts/check-contracts.py` (pr-pipeline, sdlc validators job) fails when a
copy differs from its source. When a new Architecture or UX design changes one of these files, the task that implements it
copies the new file here and updates `sources.yaml` in the same change. The consolidated picture of each feature
is in `sdlc/features/`.
