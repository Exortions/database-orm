package com.exortions.database;

import com.exortions.database.database.DatabaseConfig;
import com.exortions.database.database.DatabaseManager;
import com.exortions.database.database.annotations.Column;
import com.exortions.database.database.annotations.Id;
import com.exortions.database.database.annotations.Table;
import lombok.AllArgsConstructor;
import lombok.Getter;

public class Main {

    @Getter
    @AllArgsConstructor
    @Table(name = "users")
    public class User {
        @Id
        private final String name;
        @Column(name = "email")
        private final String email;
        @Column(name = "active")
        private boolean active;
    }

    public static void main(String[] args) {
        DatabaseManager manager = new DatabaseManager(
                new DatabaseConfig(
                        "localhost",
                        3306,
                        "test",
                        "root",
                        "password",
                        10,
                        60,
                        1000
                )
        );

        manager.enable();
    }

}
