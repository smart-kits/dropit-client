// The way in for Claude desktop, which may load this file from a program of its own instead of running it
const { VERSION, DROPIT_MCP, AUTO } = require('./server.cjs');
DROPIT_MCP.serve({ version: VERSION, auto: AUTO, views: true, app: { name: 'Claude', agent: 'claude', bundle: 'com.anthropic.claudefordesktop', url: 'claude://' } }).then(() => process.exit(0), (err) => { console.error(err.message); process.exit(1); });
