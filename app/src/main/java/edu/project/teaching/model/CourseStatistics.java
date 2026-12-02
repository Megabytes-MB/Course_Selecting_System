package edu.project.teaching.model;

import java.math.BigDecimal;

/** Counts enrollment records across all sections of the requested course and semester. */
public record CourseStatistics(String semesterName, String courseName, long enrolled, long graded,
                               BigDecimal average, BigDecimal passRate) { }
