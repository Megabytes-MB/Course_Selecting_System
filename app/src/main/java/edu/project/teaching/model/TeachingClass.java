package edu.project.teaching.model;

public record TeachingClass(long id, String classCode, long courseId, long teacherId,
                            long semesterId, int capacity) { }
