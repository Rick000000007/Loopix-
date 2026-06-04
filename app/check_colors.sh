#!/bin/sh
grep -rIn "LoopixTheme.colors" app/src/main/java/ | grep -v "Modifier" | head -n 40
