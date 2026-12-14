const { spawnSync } = require('node:child_process');
const result = spawnSync('adb', [
    'shell', 'am', 'instrument', '-w', '-e', 'firebaseEmulatorHost', '127.0.0.1',
    'tw.fridgemates.app.test/androidx.test.runner.AndroidJUnitRunner',
], { encoding: 'utf8' });
process.stdout.write(result.stdout ?? '');
process.stderr.write(result.stderr ?? '');
if (result.error || result.status !== 0 || !/OK \(\d+ tests?\)/.test(result.stdout ?? '')) {
    if (result.error) console.error(result.error.message);
    process.exitCode = 1;
}
