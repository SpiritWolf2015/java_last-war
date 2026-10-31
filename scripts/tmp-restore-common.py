import subprocess, io, os
files = subprocess.run(['git', 'diff', '--name-only', '--', 'common'],
                       capture_output=True, text=True, encoding='utf-8').stdout.split()
print('files to restore: %d' % len(files))
for f in files:
    orig = subprocess.run(['git', 'show', 'HEAD:' + f], capture_output=True).stdout
    with open(f, 'wb') as fh:
        fh.write(orig)
print('restored')
