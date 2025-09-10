package tutorial;

import java.lang.reflect.Field;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.ResultSetMetaData;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.locks.ReentrantReadWriteLock;
import java.util.stream.Collectors;

/**
 * Encapsulate an active (open) database connection object of type
 * java.sql.Connection.
 */
public class EntityManager {

	private Connection connection;
	ReentrantReadWriteLock rwl = new ReentrantReadWriteLock();

	public EntityManager(java.sql.Connection connection) {
		this.connection = connection;
	}

	public Connection getConnection() {
		return connection;
	}

	//
	// Connection handling
	//
	public boolean active() {
		try {
			return !connection.isClosed();
		} catch (SQLException e) {
			throw new IllegalStateException(e);
		}
	}

	public void close() {
		try {
			connection.close();
		} catch (SQLException e) {
			throw new IllegalStateException(e);
		}
	}

	public void beginTransaction() throws InterruptedException {
		try {
			if (connection == null) {
				throw new IllegalStateException("Connection not initialized");
			}
			try {
				rwl.writeLock().tryLock(3, TimeUnit.SECONDS);
			} catch (InterruptedException i) {
				throw new InterruptedException();
			}
			connection.setAutoCommit(false);
		} catch (SQLException e) {
			throw new IllegalStateException(e);
		}
	}

	public void commitTransaction() {
		try {
			connection.commit();
		} catch (SQLException e) {
			e.printStackTrace();
		} finally {
			rwl.writeLock().unlock();
		}
	}

	public void rollbackTransaction() {
		try {
			connection.rollback();
		} catch (SQLException e) {
			e.printStackTrace();
		} finally {
			rwl.writeLock().unlock();
		}
	}

	//
	// SQL handling
	//
	public <T> T getById(Object id, Class<T> entityType) {
		checkEntityTypeAnnotation(entityType);
		String tableName = entityType.getAnnotation(Entity.class).tableName();
		if (tableName == null || tableName.isEmpty()) {
			tableName = entityType.getSimpleName();
		}

		Field idField = null;
		for (Field field : entityType.getDeclaredFields()) {
			if (field.isAnnotationPresent(Id.class)) {
				idField = field;
				break;
			}
		}
		if (idField == null) {
			throw new IllegalStateException("No field annotated with @Id in " + entityType.getSimpleName());
		}
		String idColumn = idField.isAnnotationPresent(Column.class) ? idField.getAnnotation(Column.class).name()
				: idField.getName();

		String sql = buildSqlStatement(entityType) + " WHERE " + idColumn + " = ?";

		try (PreparedStatement stmt = connection.prepareStatement(sql)) {
			stmt.setObject(1, id);
			try (ResultSet rs = stmt.executeQuery()) {
				if (rs.next()) {
					return mapResultToEntity(rs, entityType);
				}
			}
		} catch (SQLException e) {
			e.printStackTrace();
		}

		return null;
	}

	public <T> T mapResultToEntity(ResultSet result, Class<T> entityType) throws SQLException {
		try {
			T entity = entityType.getDeclaredConstructor().newInstance();
			ResultSetMetaData metaData = result.getMetaData();
			int columnCount = metaData.getColumnCount();

			for (int i = 1; i <= columnCount; i++) {
				String columnName = metaData.getColumnLabel(i); // H2 column names (uppercase)
				Object columnValue = result.getObject(i);

				boolean fieldSet = false;

				// Try to find a matching field in the entity
				for (Field field : entityType.getDeclaredFields()) {
					field.setAccessible(true);

					// Determine the mapped column name
					String mappedColumnName = field.isAnnotationPresent(Column.class)
							? field.getAnnotation(Column.class).name()
							: field.getName();

					// H2 stores unquoted names in uppercase
					if (mappedColumnName.equalsIgnoreCase(columnName)) {
						field.set(entity, columnValue);
						fieldSet = true;
						break;
					}
				}

				// Optional: log unmapped columns
				if (!fieldSet) {
					System.out.println("No matching field for column: " + columnName);
				}
			}

			return entity;
		} catch (Exception e) {
			throw new RuntimeException("Error mapping result set to " + entityType.getSimpleName(), e);
		}
	}

	public <T> List<T> select(Class<T> entityType) {
		checkEntityTypeAnnotation(entityType);
		String sql = buildSqlStatement(entityType);
		try {
			rwl.readLock().lock();
			PreparedStatement prepStatement = connection.prepareStatement(sql);
			ResultSet result = prepStatement.executeQuery();
			List<T> resultList = mapResultSetToList(result, entityType);
			return resultList;
		} catch (SQLException e) {
			e.printStackTrace();
		} finally {
			rwl.readLock().unlock();
		}
		return null;
	}

	public <T> List<T> mapResultSetToList(ResultSet result, Class<T> entityType) throws SQLException {
		List<T> resultList = new ArrayList<>();

		while (result.next()) {
			T entity = mapResultToEntity(result, entityType);
			resultList.add(entity);
		}
		return resultList;
	}

	//
	// MDL handling
	//

	public void insert(Object entity) throws SQLException, IllegalAccessException {
		Class<?> clazz = entity.getClass();
		checkEntityTypeAnnotation(clazz);
		String tableName = clazz.getAnnotation(Entity.class).tableName();
		if (tableName == null || tableName.isEmpty()) {
			tableName = clazz.getSimpleName();
		}

		List<String> columnNames = new ArrayList<>();
		List<Object> values = new ArrayList<>();

		for (Field field : clazz.getDeclaredFields()) {
			field.setAccessible(true);
			Object value = field.get(entity);

			if (value == null) {
				continue;
			}
			String columnName = field.isAnnotationPresent(Column.class) ? field.getAnnotation(Column.class).name()
					: field.getName();

			columnNames.add(columnName);
			values.add(value);
		}

		if (columnNames.isEmpty()) {
			throw new IllegalStateException("No values to insert for entity: " + clazz.getSimpleName());
		}

		// Build SQL statement
		String columns = String.join(", ", columnNames);
		String placeholders = columnNames.stream().map(c -> "?").collect(Collectors.joining(", "));
		String sql = "INSERT INTO " + tableName + " (" + columns + ") VALUES (" + placeholders + ")";

		try (PreparedStatement stmt = connection.prepareStatement(sql)) {
			for (int i = 0; i < values.size(); i++) {
				stmt.setObject(i + 1, values.get(i));
			}
			stmt.executeUpdate();
		} catch (SQLException e) {
			System.err.println("Insert failed for entity: " + clazz.getSimpleName());
			System.err.println("SQL: " + sql);
			throw e;
		}
	}

	public void update(Object entity) throws SQLException, IllegalAccessException {
		Class<?> clazz = entity.getClass();
		checkEntityTypeAnnotation(clazz);
		String tableName = clazz.getAnnotation(Entity.class).tableName();
		if (tableName == null || tableName.isEmpty()) {
			tableName = clazz.getSimpleName();
		}
		List<String> columns = new ArrayList<>();
		List<Object> values = new ArrayList<>();
		Object idValue = null;
		Field idField = null;

		for (Field field : clazz.getDeclaredFields()) {
			field.setAccessible(true);
			Object value = field.get(entity);

			if (field.isAnnotationPresent(Id.class)) {
				idField = field;
				idValue = field.get(entity);
				continue;
			}
			if (value != null) {
				columns.add(field.getName());
				values.add(value);
			}
		}

		if (idValue == null) {
			throw new IllegalStateException("Entity " + clazz.getSimpleName() + " has null id");
		}

		// Build SQL: UPDATE table SET col1=?, col2=? WHERE id=?
		String setClause = String.join(" = ?, ", columns) + " = ?";
		String sql = "UPDATE " + tableName + " SET " + setClause + " WHERE "
				+ (idField.isAnnotationPresent(Column.class) ? idField.getAnnotation(Column.class).name()
						: idField.getName())
				+ " = ?";

		try (PreparedStatement stmt = connection.prepareStatement(sql)) {
			int i = 1;
			for (Object val : values) {
				stmt.setObject(i++, val);
			}
			stmt.setObject(i, idValue); // bind id at the end
			stmt.executeUpdate();
		}
	}

	private String buildSqlStatement(Class<?> entityType) {
		String sqlSelect = "SELECT * FROM ";
		if (entityType.isAnnotationPresent(Entity.class)) {
			String tableName = entityType.getAnnotation(Entity.class).tableName();
			// optional!!!
			if (tableName == null || tableName.isEmpty()) {
				// set class name as table name
				tableName = entityType.getSimpleName();
			}
			sqlSelect = sqlSelect + tableName;
		} else {
			// exception
			throw new IllegalStateException("No annotation @Entity present on type." + entityType);
		}
		return sqlSelect;
	}

	private void checkEntityTypeAnnotation(Class<?> entityType) {
		if (!entityType.isAnnotationPresent(Entity.class)) {
			throw new IllegalStateException("No annotation @Entity present on type: " + entityType);
		}
	}
}