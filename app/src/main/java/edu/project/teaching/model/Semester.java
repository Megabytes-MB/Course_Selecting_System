package edu.project.teaching.model;

import java.time.LocalDate;

public record Semester(long id, String name, LocalDate startDate, LocalDate endDate) { }
