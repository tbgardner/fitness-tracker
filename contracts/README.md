# contracts/

The approved design files the code builds from, copied out of the sdlc artifacts so that builds, scripts and tests never
read `sdlc/artifacts/` or `sdlc/archive/` (which lets `sdlc/run archive` move a released Brief's folder).

| File | Copy of | Read by |
|---|---|---|
| `openapi.yaml` | ARCH-001.openapi.yaml | backend and shared contract tests |
| `catalogue.yaml` | ARCH-001-catalogue.yaml | backend (bundled as a resource), integration acceptance tests |
| `theme.yaml` | UXD-002-theme.yaml | `.github/scripts/generate-theme.py`, `check-visual-refresh.sh theme`, `generate_icons.py`, infra acceptance test |

`sources.yaml` names each copy's source. `.github/scripts/check-contracts.py` (pr-pipeline, sdlc validators job) fails when a
copy differs from its source. When a new Architecture or UX design changes one of these files, the task that implements it
copies the new file here and updates `sources.yaml` in the same change. The consolidated picture of each feature
is in `sdlc/features/`.
