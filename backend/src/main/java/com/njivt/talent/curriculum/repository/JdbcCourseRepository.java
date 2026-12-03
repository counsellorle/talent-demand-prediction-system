package com.njivt.talent.curriculum.repository;

import com.njivt.talent.common.persistence.JdbcSupport;
import com.njivt.talent.curriculum.domain.Course;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;

import java.util.List;

/**
 * 课程 JDBC 仓储（M7 / REQ-13）。课程库为课程体系基础数据，重启不得丢失。
 * V4 建表含 course_name/course_type/description/status；status 缺省为 ACTIVE。
 */
public class JdbcCourseRepository extends JdbcSupport implements CourseRepository {

    private final RowMapper<Course> mapper = (rs, rowNum) -> {
        Course course = new Course();
        course.setId(rs.getLong("id"));
        course.setCourseName(rs.getString("course_name"));
        course.setCourseType(rs.getString("course_type"));
        course.setDescription(rs.getString("description"));
        course.setStatus(rs.getString("status"));
        return course;
    };

    public JdbcCourseRepository(JdbcTemplate jdbc) {
        super(jdbc);
    }

    @Override
    public List<Course> findAll() {
        return jdbc.query("SELECT * FROM course ORDER BY id", mapper);
    }

    @Override
    public void save(Course course) {
        if (course.getId() == null) {
            long id = insert("INSERT INTO course(course_name, course_type, description, status) VALUES(?,?,?,?)",
                    course.getCourseName(), course.getCourseType(), course.getDescription(),
                    course.getStatus() == null ? "ACTIVE" : course.getStatus());
            course.setId(id);
            return;
        }
        update("UPDATE course SET course_name = ?, course_type = ?, description = ?, status = ? WHERE id = ?",
                course.getCourseName(), course.getCourseType(), course.getDescription(),
                course.getStatus() == null ? "ACTIVE" : course.getStatus(), course.getId());
    }
}
