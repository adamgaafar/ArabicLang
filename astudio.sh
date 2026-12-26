#!/usr/bin/env bash
# AStudio on macOS / Linux (needs Java 8+)
DIR="$(cd "$(dirname "$0")" && pwd)"
exec java -jar "$DIR/dist/alang.jar" --studio "$@"
