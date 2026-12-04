# 成员A代表性AI纠错案例

整理日期：2026年11月25日。以下案例来自本项目真实对话和实际调试，区分用户发现、AI修改和验证证据。学生需要亲自阅读和复验，再补充自己的判断，不能将AI执行的操作写成已由本人完成。

## 案例一 中文输入乱码造成错误数据入库

### 初始生成结果

独立启动器使用new Scanner(System.in)，未显式指定字符集。启动脚本统一了Console.OutputEncoding和Java输出编码，但没有设置Console.InputEncoding。AI先前只用既有中文记录查询和ASCII菜单输入做了验证，因此“中文输出正常”的结论不能覆盖键盘中文输入。

### 用户发现与实际影响

2026年11月20日，用户手动添加学生后发来截图：菜单中文字可读，添加返回成功，但按专业查询后的姓名和专业显示替换字符。AI随后通过JDBC只读检查ID1013，确认两个字段实际包含U+FFFD，而不是仅终端字体显示错误。学号等ASCII字段仍正常，说明错误可以只影响中文输入。

### 原因分析

Windows终端输入字节的编码与Java默认解码不一致。错误发生在JDBC写入之前，数据库可以成功接收已经解码错误的字符串；SQL成功和约束通过不代表内容正确。仅设置输出编码或更换显示字体不能恢复已经丢失的原文。

### 实际修复

```powershell
[Console]::InputEncoding = [System.Text.UTF8Encoding]::new($false)
[Console]::OutputEncoding = [System.Text.UTF8Encoding]::new($false)
$OutputEncoding = [Console]::OutputEncoding
```

```java
new Scanner(System.in, StandardCharsets.UTF_8)
```

StudentDAO增加U+FFFD检测，拒绝保存并提示重新输入。已有错误记录未擅自修改，用户应在修复后的菜单中重新填写原文。数据库CHECK无法识别所有语义错误字符串，应用校验只阻止已知替换字符，不宣称能自动识别所有乱码。

### 验证证据与限制

修复后通过Windows PowerShell5.1入口以UTF-8重定向中文姓名与专业，执行新增和专业查询，再由独立JDBC逐字核对两个数据库字段，结果一致；临时验证行已清理。证据为evidence/member-a/chinese-input-roundtrip-20261120.log。H2 A02增加替换字符拒绝断言并回归通过。实际键盘输入和B的正式Main仍需学生在最终环境复验。

### 本人补充

- 本人实际复验日期：尚未填写。
- 本人观察和判断：尚未填写。
- 实际截图：待补充。

## 案例二 启动脚本在Windows PowerShell5.1无法解析

### 初始生成结果

AI生成的run-checks.ps1包含中文提示，以不带BOM的UTF-8保存，并在新版PowerShell下运行。Windows PowerShell5.1可能按系统ANSI编码解释文件，中文字节被错误解码后，解析器把后续引号和参数边界识别错误。

### 用户发现与定位

用户粘贴ParserError，报错位置指向-Dfile及右花括号。AI使用Windows PowerShell5.1的Parser.ParseFile读取同一文件，确认修复前有3个解析错误；因此不能简单删除Java参数或花括号来处理表面报错。

### 实际修复与验证

将脚本保存为UTF-8 BOM，保留原参数结构。修复后同一解析器错误数为0；在Windows PowerShell5.1执行H2的14组检查全部通过，现有MySQL菜单的学生查询、选课明细和成绩单也可运行。证据为evidence/member-a/windows-powershell51-menu-20261120.log及对应H2日志。仅本次进程的ExecutionPolicy Bypass解决脚本执行策略，不负责修复编码，两个问题需区分。

### 本人补充

- 本人使用的PowerShell版本与复验日期：尚未填写。
- 对错误原因的解释：尚未填写。
- 实际运行截图：待补充。

## 其他记录和选材建议

H2测试入口关闭DDL会话后CHECK表达式报The database has been closed的案例保留在过程记录中；对版本实现的原因判断限于本次异常堆栈，不作为MySQL生产连接管理规则。状态尾空格问题只有静态分析及修复后拒绝输入的验证，不能写成已复现修复前缺陷。

以上两个主要案例有真实用户反馈、实际修改和后续证据，适合展示编程与验证中的AI局限。课程评价覆盖数据库设计和编程，全组仍应结合B/C真实发现选取最有代表性的错误，补充学生本人分析，不保证仅凭案例数量即可取得相应分值。
