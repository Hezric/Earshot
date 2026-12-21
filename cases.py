import test_catalog as t
from pathlib import Path
def write(file,pairs):
 Path('test/'+file).write_text(''.join(v+'\t'+(k or '').strip()+'\n' for k,v in pairs),encoding='utf8')
write('rules.tsv',[(r['pattern'],r['category']) for r,_ in t.COMPILED])
write('cases.tsv',t.CASES+t.RENAME_VARIANTS+t.MIXED_CASE+[(name,'generic') for name in t.UNKNOWN_NAMES+t.BLANK_INPUTS])
