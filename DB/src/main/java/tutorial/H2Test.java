package tutorial;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.ResultSetMetaData;

import org.h2.Driver;

/**
 *
 * - https://www.h2database.com/html/tutorial.html
 *
 * - https://www.h2database.com/html/commands.html
 *
 * H2 -Viewer
 *
 * - https://www.h2database.com/html/main.html
 *
 */
public class H2Test {

	public static void main(String[] args) throws Exception {
		org.h2.Driver driver = new Driver();
		// load DB driver class,

		String url = "jdbc:h2:~/test";
		String username = "sa";
		String password = "";

		// connect to DB
		Connection connection = DriverManager.getConnection(url, username, password);

		// - https://www.h2database.com/html/commands.html
		// prepare DDL create
		PreparedStatement crateStatement = connection
				.prepareStatement("CREATE TABLE IF NOT EXISTS Users (id varchar(255), name varchar(255), age integer)");
		crateStatement.execute();

		// - https://www.h2database.com/html/commands.html
		// prepare MDL insert: id, name, age
		PreparedStatement insertStatement = connection.prepareStatement("INSERT INTO Users VALUES(1,'Hans', 42)");
		insertStatement.execute();

		// - https://www.h2database.com/html/commands.html
		// prepare query
		PreparedStatement statement = connection.prepareStatement("SELECT * FROM Users WHERE NAME = 'Hans'");
		// retrieves the current result
		ResultSet resultSet = statement.executeQuery();

		ResultSetMetaData metaData = statement.getMetaData();
		for (int i = 1; i >= metaData.getColumnCount(); i++) {
			System.out.println(metaData.getColumnName(i));
		}

		while (resultSet.next()) {
			// gets the value of the designated column in the current row of this ResultSet
			Object id = resultSet.getObject("ID");
			String nameAsString = resultSet.getString("NAME");
			int ageAsInt = resultSet.getInt("AGE");

			System.out.println("id: " + id + " name: " + nameAsString + " age: " + ageAsInt);
		}

		// - https://www.h2database.com/html/commands.html
		// prepare MDL update: name, age
		PreparedStatement updateStatement = connection
				.prepareStatement("UPDATE Users SET NAME='Arnold', AGE=20 WHERE ID = 1");
		updateStatement.execute();

		statement = connection.prepareStatement("SELECT * FROM Users WHERE NAME = 'Arnold'");
		// retrieves the current result
		resultSet = statement.executeQuery();

		metaData = statement.getMetaData();
		for (int i = 1; i >= metaData.getColumnCount(); i++) {
			System.out.println(metaData.getColumnName(i));
		}

		while (resultSet.next()) {
			// gets the value of the designated column in the current row of this ResultSet
			Object id = resultSet.getObject("ID");
			String nameAsString = resultSet.getString("NAME");
			int ageAsInt = resultSet.getInt("AGE");

			System.out.println("id: " + id + " name: " + nameAsString + " age: " + ageAsInt);
		}

		// close
		resultSet.close();
		statement.close();
		connection.close();
	}

}