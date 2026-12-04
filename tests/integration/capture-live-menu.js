async (page) => {
  const folder = 'C:/Users/megabytes/Documents/数据库作业/大作业/course-selection-system/evidence/integration/screenshots/';
  await page.setViewportSize({width:1440,height:1000});
  await page.locator('#terminal').evaluate(el=>{el.style.maxHeight='none';el.style.overflow='visible';});
  async function send(lines, expected) {
    const before=await page.locator('#terminal').innerText();
    await page.getByRole('textbox').fill(lines.join('\n'));
    await page.getByRole('button',{name:'发送输入',exact:true}).click();
    await page.waitForFunction(({before,expected})=>{
      const text=document.querySelector('#terminal').textContent;
      return text.length>before.length && text.slice(before.length).includes(expected);
    },{before,expected});
    return await page.locator('#terminal').innerText();
  }
  async function restart() {
    await page.waitForFunction(()=>document.querySelector('#state').textContent==='Java 进程已结束');
    await page.getByRole('button',{name:'启动正式 Main',exact:true}).click();
    await page.waitForFunction(()=>document.querySelector('#state').textContent==='Java 进程运行中' && document.querySelector('#terminal').textContent.includes('高校选课系统') && !document.querySelector('#terminal').textContent.includes('[Java process exit='));
  }
  async function shot(name) {await page.screenshot({path:folder+name,fullPage:true});}
  const key='S'+Date.now().toString(36);
  let text=await send(['1','1',key,'实时中文甲','软件工程'],'添加成功，ID=');
  const sid=/添加成功，ID=(\d+)/.exec(text)[1];
  await send(['2',sid,'4',sid,key,'实时中文乙','计算机科学与技术','2',sid,'0','0'],'[Java process exit=0]');
  await shot('A01-student-create-read-update.png');
  await restart();
  text=await send(['1','1',key+'D','临时删除学生','软件工程'],'添加成功，ID=');
  const deleted=/添加成功，ID=(\d+)/.exec(text)[1];
  await send(['5',deleted,'2',deleted,'0','0'],'[Java process exit=0]');
  await shot('A02-student-delete.png');
  await restart();
  await send(['1','6',sid,'2009','9',sid,'0','0'],'[Java process exit=0]');
  await shot('A03-enroll.png');
  await restart();
  await send(['1','7',sid,'2009','9',sid,'6',sid,'2009','9',sid,'0','0'],'[Java process exit=0]');
  await shot('A04-withdraw-reenroll.png');
  await restart();
  await send(['1','8',sid,'2009','88.50','10',sid,'8',sid,'2009','92.75','10',sid,'0','0'],'[Java process exit=0]');
  await shot('A05-grade-create-update-transcript.png');
  await restart();
  text=await send(['2','1',key+'T','实时教师甲'],'添加成功，ID=');
  const tid=/添加成功，ID=(\d+)/.exec(text)[1];
  await send(['2',tid,'4',tid,key+'T','实时教师乙','2',tid,'5',tid,'2',tid,'0','0'],'[Java process exit=0]');
  await shot('B01-teacher-crud.png');
  await restart();
  text=await send(['2','6',key+'C','实时课程甲','2.0'],'添加成功，ID=');
  const cid=/添加成功，ID=(\d+)/.exec(text)[1];
  await send(['7',cid,'9',cid,key+'C','实时课程乙','3.5','7',cid,'10',cid,'7',cid,'0','0'],'[Java process exit=0]');
  await shot('B02-course-crud.png');
  await restart();
  await send(['1','1',key+'K'],'姓名：');
  await page.getByRole('textbox').focus();
  return {studentId:sid,deletedStudentId:deleted,deletedTeacherId:tid,deletedCourseId:cid,studentNo:key,keyboardStudentNo:key+'K',classId:2009,screenshots:7,keyboardStatus:'等待本人在文本框键入中文姓名和专业，每行一项，点击发送输入'};
}
