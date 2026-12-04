package edu.project.teaching;

import edu.project.teaching.model.ClassCount;
import edu.project.teaching.model.CourseStatistics;
import edu.project.teaching.model.RosterEntry;
import edu.project.teaching.model.Semester;
import edu.project.teaching.model.TeachingClass;
import edu.project.teaching.service.TeachingClassService;
import java.math.BigDecimal;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.List;
import java.util.NoSuchElementException;
import java.util.Optional;
import java.util.Scanner;

public final class TeachingMenu {
    private final TeachingClassService service = new TeachingClassService();

    public void run(Scanner scanner) {
        while (true) {
            System.out.println("\n学期与教学班"
                    + "\n1 新增学期  2 查询学期  3 学期列表  4 修改学期  5 删除学期"
                    + "\n6 新增教学班  7 查询教学班  8 教学班列表  9 修改教学班资料  10 删除教学班"
                    + "\n11 调整容量  12 按人数筛班  13 班级名单  14 学期课程统计  0 返回");
            if (!scanner.hasNextLine()) return;
            String choice = scanner.nextLine().strip();
            try {
                switch (choice) {
                    case "0" -> { return; }
                    case "1" -> {
                        long created = service.addSemester(read(scanner, "学期名"), date(scanner, "开始日期"), date(scanner, "结束日期"));
                        System.out.println("已新增学期 ID=" + created);
                    }
                    case "2" -> {
                        Optional<Semester> row = service.semester(id(scanner, "学期 ID"));
                        row.ifPresentOrElse(TeachingMenu::showSemester, () -> System.out.println("学期不存在"));
                    }
                    case "3" -> {
                        List<Semester> rows = service.semesters();
                        if (rows.isEmpty()) System.out.println("暂无学期");
                        rows.forEach(TeachingMenu::showSemester);
                    }
                    case "4" -> outcome(service.updateSemester(id(scanner, "学期 ID"), read(scanner, "新学期名"),
                            date(scanner, "开始日期"), date(scanner, "结束日期")), "修改学期");
                    case "5" -> outcome(service.deleteSemester(id(scanner, "学期 ID")), "删除学期");
                    case "6" -> {
                        long created = service.addClass(read(scanner, "班号"), id(scanner, "课程 ID"),
                                id(scanner, "教师 ID"), id(scanner, "学期 ID"), integer(scanner, "初始容量"));
                        System.out.println("已新增教学班 ID=" + created);
                    }
                    case "7" -> {
                        Optional<TeachingClass> row = service.teachingClass(id(scanner, "教学班 ID"));
                        row.ifPresentOrElse(TeachingMenu::showClass, () -> System.out.println("教学班不存在"));
                    }
                    case "8" -> {
                        List<TeachingClass> rows = service.classes();
                        if (rows.isEmpty()) System.out.println("暂无教学班");
                        rows.forEach(TeachingMenu::showClass);
                    }
                    case "9" -> outcome(service.updateClass(id(scanner, "教学班 ID"), read(scanner, "新班号"),
                            id(scanner, "课程 ID"), id(scanner, "教师 ID"), id(scanner, "学期 ID")), "修改教学班");
                    case "10" -> outcome(service.deleteClass(id(scanner, "教学班 ID")), "删除教学班");
                    case "11" -> {
                        service.adjustCapacity(id(scanner, "教学班 ID"), integer(scanner, "新容量"));
                        System.out.println("容量已更新");
                    }
                    case "12" -> {
                        List<ClassCount> rows = service.classCounts(integer(scanner, "最低有效人数"));
                        if (rows.isEmpty()) System.out.println("没有达到该人数的教学班");
                        for (ClassCount row : rows) {
                            System.out.printf("ID=%d  班号=%s  已选人数=%d%n", row.classId(), row.classCode(), row.enrolled());
                        }
                    }
                    case "13" -> {
                        List<RosterEntry> rows = service.roster(id(scanner, "教学班 ID"));
                        if (rows.isEmpty()) System.out.println("无有效选课记录");
                        for (RosterEntry row : rows) {
                            System.out.printf("学号=%s  姓名=%s  成绩=%s%n", row.studentNo(), row.name(), score(row.score()));
                        }
                    }
                    case "14" -> {
                        Optional<CourseStatistics> result = service.statistics(id(scanner, "学期 ID"), id(scanner, "课程 ID"));
                        result.ifPresentOrElse(TeachingMenu::showStatistics, () -> System.out.println("该学期未开设此课程"));
                    }
                    default -> System.out.println("请输入菜单编号");
                }
            } catch (NumberFormatException e) {
                System.out.println("操作未完成：请输入范围内的整数");
            } catch (DateTimeParseException e) {
                System.out.println("操作未完成：请输入有效日期，格式为 yyyy-MM-dd");
            } catch (IllegalArgumentException e) {
                System.out.println("操作未完成：" + e.getMessage());
            } catch (SQLException e) {
                System.out.println(databaseMessage(e));
            } catch (NoSuchElementException e) {
                return;
            }
        }
    }

    private static String databaseMessage(SQLException error) {
        return switch (error.getErrorCode()) {
            case 1062 -> "操作未完成：学期名或班号重复";
            case 1451 -> "操作未完成：存在关联的教学班或选课记录";
            case 1452 -> "操作未完成：指定的学期、课程或教师不存在";
            case 1048, 1264, 1265, 1292, 1366, 1406, 3819 -> "操作未完成：字段违反约束、编码或取值范围";
            case 1205, 1213 -> "其他事务正在修改相关数据，请稍后重试";
            case 1146 -> "所需数据表尚未创建，请核对建表顺序";
            default -> "数据库操作失败，请检查连接、权限及数据表（SQLState=" + error.getSQLState()
                    + "，错误码=" + error.getErrorCode() + "）";
        };
    }

    private static String read(Scanner scanner, String label) {
        System.out.print(label + "：");
        return scanner.nextLine().strip();
    }

    private static long id(Scanner scanner, String label) {
        return Long.parseLong(read(scanner, label));
    }

    private static int integer(Scanner scanner, String label) {
        return Integer.parseInt(read(scanner, label));
    }

    private static LocalDate date(Scanner scanner, String label) {
        return LocalDate.parse(read(scanner, label + " (yyyy-MM-dd)"));
    }

    private static void outcome(boolean changed, String action) {
        System.out.println(changed ? action + "成功" : "未修改记录，请核对 ID 和输入值");
    }

    private static void showSemester(Semester row) {
        System.out.printf("ID=%d  学期=%s  开始=%s  结束=%s%n", row.id(), row.name(), row.startDate(), row.endDate());
    }

    private static void showClass(TeachingClass row) {
        System.out.printf("ID=%d  班号=%s  课程ID=%d  教师ID=%d  学期ID=%d  容量=%d%n",
                row.id(), row.classCode(), row.courseId(), row.teacherId(), row.semesterId(), row.capacity());
    }

    private static String score(BigDecimal value) {
        return value == null ? "暂无成绩" : value.toPlainString();
    }

    private static void showStatistics(CourseStatistics row) {
        String rate = row.passRate() == null ? "暂无成绩" : row.passRate().toPlainString() + "%";
        System.out.printf("%s  %s  选课人次=%d  已出成绩=%d  均分=%s  及格率=%s%n",
                row.semesterName(), row.courseName(), row.enrolled(), row.graded(), score(row.average()), rate);
    }
}
