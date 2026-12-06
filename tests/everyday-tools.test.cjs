const assert = require('node:assert/strict');
const T = require('../backend/everyday-tools.js');

// Translation: only the words to translate, never "to telugu".
assert.equal(T.translatePhrase('translate thank you to telugu'), 'thank you');
assert.equal(T.translatePhrase('translate to telugu good morning'), 'good morning');
assert.equal(T.translatePhrase('translate "how are you" into telugu'), 'how are you');
assert.equal(T.translatePhrase('translate good night in telugu language'), 'good night');
assert.equal(T.translatePhrase('english to telugu where is the station'), 'where is the station');
assert.match(T.runLocalTool('translate', 'translate thank you to telugu').message, /“thank you”/);
assert.equal(T.runLocalTool('translate', 'translate thank you to telugu').needsAI, true);

// Tool detection and local answers.
assert.equal(T.detectEverydayTool('what time is it'), 'time');
assert.match(T.runLocalTool('time', 'what time is it').message, /\(IST\)\.$/);
assert.equal(T.detectEverydayTool('flip a coin'), 'dice');
assert.match(T.runLocalTool('dice', 'flip a coin').message, /Heads|Tails/);
const pw = T.runLocalTool('password', 'generate a strong password').message.match(/: (\S+)$/)[1];
assert.equal(pw.length, 20);
console.log('everyday tools tests passed');
// "motivate me" / "inspire me" are requests on their own.
assert.equal(T.detectEverydayTool('motivate me'), 'motivation');
assert.equal(T.explicit('motivate me', 'motivation'), true);
assert.equal(T.explicit('inspire me today', 'motivation'), true);
assert.equal(T.explicit('quotes are nice', 'motivation'), false);
// "play X on youtube" searches for X (it was missed before); nothing auto-plays.
assert.equal(T.detectEverydayTool('play believer on youtube'), 'youtubeSearch');
assert.match(T.runLocalTool('youtubeSearch', 'play believer on youtube').url, /search_query=believer$/);
assert.match(T.runLocalTool('youtubeSearch', 'youtube song kesariya').url, /search_query=kesariya$/);
console.log('everyday tools explicit-request tests passed');
