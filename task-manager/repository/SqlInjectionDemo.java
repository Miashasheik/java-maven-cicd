
package com.miasha.task_manager.repository;

import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Statement;

public class SqlInjectionDemo {

    public void findUser(Connection connection, String username)
            throws SQLException {

        String query = "SELECT * FROM users WHERE username = '" + username + "'";

        Statement statement = connection.createStatement();
        statement.executeQuery(query);
    }
}
