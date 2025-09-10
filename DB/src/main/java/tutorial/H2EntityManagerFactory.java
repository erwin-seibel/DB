package tutorial;

import java.io.File;
import java.lang.reflect.Field;
import java.net.URL;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;

public class H2EntityManagerFactory implements EntityManagerFactory {

	private String jdbcUrl = "";
	private String user = "";
	private String password = "";

	public H2EntityManagerFactory(String jdbcUrl, String user, String password) {
		this.jdbcUrl = jdbcUrl;
		this.user = user;
		this.password = password;

		// TODO
		createOrUpdateDatabaseSchema();

	}

	@Override
	public EntityManager getEntityManager() {
		try {
			Connection connection = DriverManager.getConnection(jdbcUrl, user, password);
			return new EntityManager(connection);
		} catch (SQLException e) {
			throw new IllegalStateException("Failed to create EntityManager", e);
		}
	}

	//
	// DDL handling
	//

	private void createOrUpdateDatabaseSchema() {

		List<Class<?>> entityTypes = scanClassPathForEntityTypes();

		EntityManager em = getEntityManager();
		Connection con = em.getConnection();

		for (Class<?> entityType : entityTypes) {
			String ddlStatement = buildDdlStatement(entityType);
			try (PreparedStatement prepStatement = con.prepareStatement(ddlStatement)) {
				prepStatement.execute();
				System.out.println("Table created or exists for: " + entityType.getSimpleName());
			} catch (SQLException e) {
				System.err.println("Failed to create table for: " + entityType.getSimpleName());
				e.printStackTrace();
			}
		}
	}

	private List<Class<?>> scanClassPathForEntityTypes() {
		List<Class<?>> entityTypes = new ArrayList<>();

		String packageName = "tutorial";
		String path = packageName.replace('.', '/');

		try {
			ClassLoader classLoader = Thread.currentThread().getContextClassLoader();
			URL resource = classLoader.getResource(path);
			if (resource == null) {
				return entityTypes;
			}

			File directory = new File(resource.toURI());
			if (!directory.exists()) {
				return entityTypes;
			}

			for (File file : directory.listFiles()) {
				String fileName = file.getName();
				if (fileName.endsWith(".class")) {
					String className = packageName + "." + fileName.substring(0, fileName.length() - 6);
					Class<?> clazz = Class.forName(className);
					if (clazz.isAnnotationPresent(Entity.class)) {
						entityTypes.add(clazz);
					}
				}
			}
		} catch (Exception e) {
			e.printStackTrace();
		}

		return entityTypes;
	}

	private String buildDdlStatement(Class<?> entityType) {

		checkEntityTypeAnnotation(entityType);

		String tableName = entityType.getAnnotation(Entity.class).tableName();
		if (tableName == null || tableName.isEmpty()) {
			tableName = entityType.getSimpleName();
		}

		StringBuilder statement = new StringBuilder("CREATE TABLE IF NOT EXISTS " + tableName + " (");

		Field[] fields = entityType.getDeclaredFields();
		boolean first = true;

		for (Field field : fields) {
			if (!first) {
				statement.append(", ");
			}

			String columnName = field.isAnnotationPresent(Column.class) ? field.getAnnotation(Column.class).name()
					: field.getName();

			String sqlType = javaTypeToSqlType(field.getType());

			statement.append(columnName).append(" ").append(sqlType);

			if (field.isAnnotationPresent(Id.class)) {
				statement.append(" PRIMARY KEY");
			}

			first = false;
		}

		statement.append(")");
		return statement.toString();
	}

	private void checkEntityTypeAnnotation(Class<?> entityType) {
		if (!entityType.isAnnotationPresent(Entity.class)) {
			throw new IllegalStateException("No annotation @Entity present on type: " + entityType);
		}
	}

	public String javaTypeToSqlType(Class<?> type) {
		if (type == Integer.class || type == int.class) {
			return "INTEGER";
		} else if (type == Long.class || type == long.class) {
			return "BIGINT";
		} else if (type == String.class) {
			return "VARCHAR(255)";
		} else if (type == Boolean.class || type == boolean.class) {
			return "BOOLEAN";
		} else if (type == Double.class || type == double.class) {
			return "DOUBLE";
		} else if (type == Float.class || type == float.class) {
			return "FLOAT";
		}
		return "TEXT";
	}
}