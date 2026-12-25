import glob,re
for f in glob.glob('app/build/test-results/**/*.xml',recursive=True):
    s=open(f).read()
    for m in re.finditer(r'<testcase name="([^"]+)"[^>]*>\s*<failure message="([^"]*)"[^>]*>(.{0,1500})',s,re.S): print('FAILED',m.group(1),m.group(3),sep='\n')
