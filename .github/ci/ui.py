import re, sys, xml.etree.ElementTree as ET
# usage: ui.py edit N   -> centre of Nth EditText
#        ui.py texts    -> EditText texts and Switch checked states
nodes = list(ET.parse('ci-out/ui.xml').iter('node'))
edits = [n for n in nodes if n.get('class') == 'android.widget.EditText']
def centre(n):
    x1, y1, x2, y2 = map(int, re.findall(r'\d+', n.get('bounds')))
    return (x1 + x2) // 2, (y1 + y2) // 2
if sys.argv[1] == 'edit':
    i = int(sys.argv[2])
    if i < len(edits):
        print(*centre(edits[i]))
elif sys.argv[1] == 'editend':
    i = int(sys.argv[2])
    if i < len(edits):
        x1, y1, x2, y2 = map(int, re.findall(r'\d+', edits[i].get('bounds')))
        print(x2 - 4, y2 - 4)
elif sys.argv[1] == 'texts':
    for i, n in enumerate(edits):
        print('EDIT', i, repr(n.get('text')))
    for n in nodes:
        if n.get('checkable') == 'true':
            print('SWITCH checked=' + n.get('checked'))
elif sys.argv[1] == 'card':
    q = sys.argv[2]
    for n in nodes:
        if n.get('class') != 'android.widget.EditText' and q in ((n.get('text') or '') + ' ' + (n.get('content-desc') or '')):
            print(*centre(n))
            break
