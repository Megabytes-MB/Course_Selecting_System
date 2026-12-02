"""Build A's report and ER exports from repository Markdown. Requires reportlab, Pillow, pypdfium2."""
from pathlib import Path
import argparse, re, html, textwrap
from reportlab.pdfbase import pdfmetrics
from reportlab.pdfbase.ttfonts import TTFont
from reportlab.platypus import SimpleDocTemplate, Paragraph, Spacer, Table, TableStyle, PageBreak, CondPageBreak, Image, KeepTogether
from reportlab.lib.styles import ParagraphStyle
from reportlab.lib import colors
from reportlab.lib.pagesizes import A4
from PIL import Image as PILImage, ImageDraw, ImageFont
import pypdfium2 as pdfium

parser=argparse.ArgumentParser()
parser.add_argument('--qa-dir', required=True)
parser.add_argument('--font', default='C:/Windows/Fonts/simhei.ttf')
args=parser.parse_args()
root=Path(__file__).resolve().parents[3]
qa=Path(args.qa_dir); qa.mkdir(parents=True,exist_ok=True)
out=root/'output/pdf/member-a'; out.mkdir(parents=True,exist_ok=True)
assets=root/'docs/member-a'
fontpath=args.font
pdfmetrics.registerFont(TTFont('Chinese',fontpath))
font=lambda size: ImageFont.truetype(fontpath,size)
W,H=1600,1360
im=PILImage.new('RGB',(W,H),'white'); d=ImageDraw.Draw(im)
svgparts=[f'<svg xmlns="http://www.w3.org/2000/svg" width="{W}" height="{H}" viewBox="0 0 {W} {H}"><rect width="100%" height="100%" fill="white"/>']
def label(x,y,s,size=26,color='#202733'):
    d.text((x,y),s,font=font(size),fill=color)
    svgparts.append(f'<text x="{x}" y="{y+size}" font-family="SimHei,Microsoft YaHei,sans-serif" font-size="{size}" fill="{color}">{html.escape(s)}</text>')
def line(points):
    d.line(points, fill='#526170',width=4)
    svgparts.append('<polyline points="'+' '.join(f'{x},{y}' for x,y in points)+'" fill="none" stroke="#526170" stroke-width="4"/>')
def box(x,y,w,title,fields):
    h=75+len(fields)*46+24
    d.rectangle((x,y,x+w,y+h),fill='white',outline='#4b5968',width=3)
    d.rectangle((x,y,x+w,y+64),fill='#e9eff5',outline='#4b5968',width=2)
    svgparts.append(f'<rect x="{x}" y="{y}" width="{w}" height="{h}" fill="white" stroke="#4b5968" stroke-width="3"/><rect x="{x}" y="{y}" width="{w}" height="64" fill="#e9eff5" stroke="#4b5968"/>')
    label(x+20,y+13,title,30)
    for i,s in enumerate(fields): label(x+20,y+80+i*46,s,25)
    return h
label(65,25,'学生与选课成绩模块 E-R 逻辑片段',40)
label(65,82,'学生与教学班的 M:N 联系通过 enrollment 转换为两条 1:N 联系',25,'#526170')
box(65,175,570,'STUDENT 学生（A）',['id BIGINT  PK','student_no VARCHAR(20)  UK','name VARCHAR(50)','major VARCHAR(100)'])
box(940,175,595,'ENROLLMENT 选课（A）',['id BIGINT  PK','student_id BIGINT  FK','teaching_class_id BIGINT  FK','status VARCHAR(10)','selected_at DATETIME(6)','withdrawn_at DATETIME(6) NULL','score DECIMAL(5,2) NULL'])
box(940,865,595,'TEACHING_CLASS 教学班（C）',['id BIGINT  PK','class_code VARCHAR(30)','course_id BIGINT  FK','semester_id BIGINT  FK','capacity INT'])
box(65,865,570,'COURSE 课程（B）',['id BIGINT  PK','name VARCHAR(100)','credits DECIMAL(4,1)'])
line([(635,330),(940,330)]); label(655,286,'1',28); label(840,286,'0..N',28); label(705,352,'选课',26)
line([(1230,865),(1230,596)]); label(1250,806,'1',28); label(1250,660,'0..N',28)
line([(635,1010),(940,1010)]); label(655,965,'1',28); label(840,965,'0..N',28); label(705,1030,'开班',26)
label(65,1250,'UK(student_id, teaching_class_id)；每条选课必须关联一个学生和一个教学班。',25)
label(65,1292,'B/C 仅显示与 A 接口相关字段；教师、学期及完整六表关系由集成图补全。',25,'#526170')
svgparts.append('</svg>')
im.save(assets/'ER图.png')
(assets/'ER图.svg').write_text('\n'.join(svgparts),encoding='utf-8')
styles={
 'title':ParagraphStyle('title',fontName='Chinese',fontSize=22,leading=30,spaceAfter=18),
 'h1':ParagraphStyle('h1',fontName='Chinese',fontSize=17,leading=24,spaceBefore=10,spaceAfter=12,keepWithNext=True),
 'h2':ParagraphStyle('h2',fontName='Chinese',fontSize=13,leading=19,spaceBefore=12,spaceAfter=7,keepWithNext=True),
 'h3':ParagraphStyle('h3',fontName='Chinese',fontSize=11,leading=17,spaceBefore=8,spaceAfter=5,keepWithNext=True),
 'body':ParagraphStyle('body',fontName='Chinese',fontSize=10,leading=16,spaceAfter=7,wordWrap='CJK'),
 'small':ParagraphStyle('small',fontName='Chinese',fontSize=8.2,leading=12,spaceAfter=3,wordWrap='CJK'),
 'code':ParagraphStyle('code',fontName='Chinese',fontSize=8,leading=12,spaceAfter=2,wordWrap='CJK'),
}
pagewidth,pageheight=A4
usable=pagewidth-84

def clean(s):
 s=re.sub(r'\[([^]]+)\]\([^)]+\)',r'\1',s)
 s=s.replace('`','').replace('**','')
 return html.escape(s)
def para(s,style='body'): return Paragraph(clean(s),styles[style])

def markdown(path):
 lines=path.read_text(encoding='utf-8-sig').splitlines(); result=[]; i=0
 while i<len(lines):
  line0=lines[i].strip()
  if not line0: i+=1; continue
  if line0.startswith('```'):
   lang=line0[3:].strip(); block=[]; i+=1
   while i<len(lines) and not lines[i].strip().startswith('```'): block.append(lines[i]); i+=1
   i+=1
   if lang=='mermaid':
    result += [Image(str(assets/'ER图.png'),width=usable,height=usable*H/W),Spacer(1,8)]
   else:
    for code in block:
     for wrapped in textwrap.wrap(code,width=82,replace_whitespace=False,drop_whitespace=False) or [' ']: result.append(para(wrapped,'code'))
    result.append(Spacer(1,8))
   continue
  if line0.startswith('|'):
   rows=[]
   while i<len(lines) and lines[i].strip().startswith('|'):
    cells=[x.strip() for x in lines[i].strip().strip('|').split('|')]
    if not all(re.fullmatch(r':?-+:?',x or ' ') for x in cells): rows.append(cells)
    i+=1
   n=max(map(len,rows)); ratios={2:[.27,.73],3:[.20,.26,.54],4:[.13,.25,.25,.37],5:[.07,.29,.40,.12,.12]}.get(n,[1/n]*n)
   if len(ratios)!=n: ratios=[1/n]*n
   data=[[para(x,'small') for x in r+['']*(n-len(r))] for r in rows]
   table=Table(data,colWidths=[usable*x for x in ratios],repeatRows=1,hAlign='LEFT')
   table.setStyle(TableStyle([('BACKGROUND',(0,0),(-1,0),colors.HexColor('#e8edf2')),('GRID',(0,0),(-1,-1),.45,colors.HexColor('#cbd0d5')),('VALIGN',(0,0),(-1,-1),'MIDDLE'),('LEFTPADDING',(0,0),(-1,-1),7),('RIGHTPADDING',(0,0),(-1,-1),7),('TOPPADDING',(0,0),(-1,-1),6),('BOTTOMPADDING',(0,0),(-1,-1),6)]))
   result += [table,Spacer(1,10)]; continue
  match=re.match(r'^(#{1,4})\s+(.*)',line0)
  if match:
   lvl=len(match[1]); result.append(para(match[2],'h1' if lvl==1 else 'h2' if lvl==2 else 'h3')); i+=1; continue
  result.append(para(line0)); i+=1
 return result

def footer(c,doc):
 c.setFont('Chinese',8); c.setFillColor(colors.HexColor('#5c6570'))
 c.drawString(42,26,'高校学生选课与成绩管理系统  成员A')
 c.drawRightString(pagewidth-42,26,str(doc.page))

sections=[('一 业务需求分析','docs/member-a/01_需求分析.md'),('二 概念结构设计','docs/member-a/02_概念设计.md'),('三 逻辑结构与规范化','docs/member-a/03_逻辑设计与规范化.md'),('四 测试与验证','docs/member-a/04_测试报告.md'),('五 AI纠错案例','ai-records/member-a/代表性AI纠错案例.md'),('六 AI辅助效果评价草稿','ai-records/member-a/辅助效果评价草稿.md')]
story=[para('学生与选课成绩模块设计与验证报告','title'),para('高校学生选课与成绩管理系统','h2'),para('成员 A 负责 student 与 enrollment，完成从需求、E-R 建模、逻辑设计、SQL 到 JDBC 与测试的模块材料。本文对应 A 的独立实现；跨模块接口以团队集成基线和真实成员确认记录为准。'),para('整理日期  2026年11月25日'),para('实际验证记录：2026年11月20日 MySQL 8.0.45 的14组检查通过，后续中文输入针对性验证通过；2026年11月25日 H2 的14组回归检查通过。MySQL 8.4、JDK17原生环境、B/C正式模块联合验收和真实截图仍待完成。'),Spacer(1,18),para('内容导航','h2')]
for title,_ in sections: story.append(para(title))
story.append(PageBreak())
for title,rel in sections:
 story.append(PageBreak() if '辅助效果评价' in rel else CondPageBreak(130)); story+=markdown(root/rel)
pdfpath=out/'成员A设计与验证报告.pdf'
SimpleDocTemplate(str(pdfpath),pagesize=A4,rightMargin=42,leftMargin=42,topMargin=40,bottomMargin=44,title='学生与选课成绩模块设计与验证报告',author='Course Selecting System').build(story,onFirstPage=footer,onLaterPages=footer)
pdf=pdfium.PdfDocument(str(pdfpath)); thumbs=[]
for index in range(len(pdf)):
 page=pdf[index]; bmp=page.render(scale=1.5); image=bmp.to_pil(); image.save(qa/f'page-{index+1:02}.png')
 thumb=image.copy(); thumb.thumbnail((298,430)); tile=PILImage.new('RGB',(320,465),'#dfe3e8'); tile.paste(thumb,((320-thumb.width)//2,10)); ImageDraw.Draw(tile).text((12,440),f'Page {index+1}',font=font(15),fill='black'); thumbs.append(tile)
for start in range(0,len(thumbs),6):
 sheet=PILImage.new('RGB',(960,930),'white')
 for j,tile in enumerate(thumbs[start:start+6]): sheet.paste(tile,((j%3)*320,(j//3)*465))
 sheet.save(qa/f'contact-{start//6+1}.png')
print(f'PDF: {pdfpath}; pages: {len(pdf)}')
print(f'ER exports: {assets/"ER图.png"}, {assets/"ER图.svg"}')
print(f'QA images: {qa}')