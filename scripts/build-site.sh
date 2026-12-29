#!/usr/bin/env bash
# Assembles the static showcase in dist-site/: landing page, replay demo and benchmark results.
set -euo pipefail
cd "$(dirname "$0")/.."
rm -rf dist-site
mkdir -p dist-site/results dist-site/images
cp site/index.html dist-site/
cp docs/results/*.json dist-site/results/
cp docs/images/demo.png docs/images/og.png dist-site/images/
(cd frontend && npm run build:demo -- --outDir ../dist-site/demo --emptyOutDir)
touch dist-site/.nojekyll
