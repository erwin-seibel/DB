package tutorial;

import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.List;

public class H2TestEntityManager {

	// JSP -
	public static void main(String[] args) {
		String jdbcUrl = "jdbc:h2:~/test";
		String user = "sa";
		String password = "";

		// create table runs..
		EntityManager entityManager = new H2EntityManagerFactory(jdbcUrl, user, password).getEntityManager();

		// create table runs..
		Student student = new Student();
		student.setId(1);
		student.setName("name-1");

		try {
			Connection connection = entityManager.getConnection();
			try (Statement stmt = connection.createStatement()) {
				stmt.execute("DELETE FROM Student");
				System.out.println("Cleared Student table for fresh test.");
			} catch (SQLException e) {
				e.printStackTrace();
			}
			entityManager.beginTransaction();
			entityManager.insert(student);
			entityManager.commitTransaction();
		} catch (Exception e) {
			entityManager.rollbackTransaction();
			e.printStackTrace();
		}

		Student studentbyId = entityManager.getById(1L, Student.class);
		System.out.println(studentbyId.toString());

		List<Student> studends = entityManager.select(Student.class);
		for (Student student2 : studends) {
			System.out.println(student2.toString());
		}

		// create table runs..
		Student student1 = new Student();
		student1.setId(1);
		student1.setName("name-2");
		try {
			entityManager.beginTransaction();
			entityManager.update(student1);
			entityManager.commitTransaction();
		} catch (Exception e) {
			entityManager.rollbackTransaction();
			e.printStackTrace();
		}
		Student studentbyId2 = entityManager.getById(1L, Student.class);
		System.out.println(studentbyId2.toString());
		entityManager.close();

	}

	@Entity(tableName = "Student") // <- marker to expose this object for the persistent library frame
	public static class Student {

		@Id // use field name
		private Integer id;

		@Column(name = "name") // use parameter value as name
		private String name;

		public String getName() {
			return name;
		}

		public Integer getId() {
			return id;
		}

		public void setId(Integer id) {
			this.id = id;
		}

		public void setName(String name) {
			this.name = name;
		}

		@Override
		public String toString() {
			return "Student [id=" + id + ", name=" + name + "]";
		}

	}

}