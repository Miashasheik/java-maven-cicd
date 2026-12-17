
package com.miasha.task_manager.repository;

public class SqlInjectionDemo {

    public String buildQuery(String username) {
        String query = "SELECT * FROM users WHERE username = '" + username + "'";
        return query;
    }
}
