const fs = require('fs');

const filepath = "app/src/main/java/com/example/plugins/synths/novasynth/ui/NovaSynthUI.kt";
let content = fs.readFileSync(filepath, 'utf8');

const betterRegex = /var\s+([a-zA-Z0-9_]+)\s+by\s+remember\([^)]+\)\s*\{\s*mutableStateOf\((synth\.getParameterValue\("[^"]+"\)[^)]*)\)\s*\}/g;
let finalContent = content.replace(betterRegex, 'var $1 = $2');

fs.writeFileSync(filepath, finalContent);
console.log("Rewrote NovaSynthUI.kt state hoisting.");
