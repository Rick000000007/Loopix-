const fs = require('fs');

const filepath = "app/src/main/java/com/example/plugins/synths/novasynth/ui/NovaSynthUI.kt";
let content = fs.readFileSync(filepath, 'utf8');

// Replace: var SOMETHING by remember(...) { mutableStateOf(EXPRESSION) }
// With: var SOMETHING = EXPRESSION

const stateRegex = /var\s+([a-zA-Z0-9_]+)\s+by\s+remember\([^)]+\)\s*\{\s*mutableStateOf\(([^)]+)\)\s*\}/g;

const newContent = content.replace(stateRegex, 'var $1 = $2');

// Need to safely handle cases with nested parens, e.g., mutableStateOf(synth.getParameterValue("key") > 0.5f)
// A better regex:
const betterRegex = /var\s+([a-zA-Z0-9_]+)\s+by\s+remember\([^)]+\)\s*\{\s*mutableStateOf\((synth\.getParameterValue\("[^"]+"\)[^)]*)\)\s*\}/g;
let finalContent = content.replace(betterRegex, 'var $1 = $2');

fs.writeFileSync(filepath, finalContent);
console.log("Rewrote NovaSynthUI.kt state hoisting.");


