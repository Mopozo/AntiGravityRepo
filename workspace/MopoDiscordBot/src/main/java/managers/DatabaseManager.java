package managers;

import com.zaxxer.hikari.HikariConfig;
import com.zaxxer.hikari.HikariDataSource;
import org.h2.jdbcx.JdbcDataSource;

import java.io.File;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.SQLException;

public class DatabaseManager {

    private final HikariDataSource dataSource;

    public DatabaseManager(File parentFolder) {
        File file = new File(parentFolder, "database");

        JdbcDataSource h2 = new JdbcDataSource();

        h2.setURL("jdbc:h2:file:" + file.getAbsolutePath());
        h2.setUser("h2");
        h2.setPassword("");

        HikariConfig config = new HikariConfig();
        config.setDataSource(h2);
        config.setMaximumPoolSize(4);
        config.setConnectionTimeout(5000);
        config.setPoolName("Mopo-Discord-Pool");

        dataSource = new HikariDataSource(config);
    }

    public Connection getConnection() throws SQLException {
        return dataSource.getConnection();
    }

    public void close() {
        dataSource.close();
    }

    public void createTable() throws SQLException {
        String sql = """
                CREATE TABLE IF NOT EXISTS players (
                userid INT NOT NULL,
                username VARCHAR(255) NOT NULL,
                money BIGINT NOT NULL DEFAULT 0,
                exp BIGINT NOT NULL DEFAULT 0,
                level INT NOT NULL DEFAULT 0
                )
                """;

        try (Connection connection = dataSource.getConnection();
             PreparedStatement preparedStatement = connection.prepareStatement(sql)) {
            preparedStatement.executeUpdate();
        }
    }

    public boolean updateUser(int userID, String username) {
        String sql = """
                MERGE INTO players(userid, username)
                KEY (userid)
                VALUES (?,?)
                """;

        try (Connection connection = dataSource.getConnection();
        PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setInt(1, userID);
            statement.setString(2, username);
            return statement.executeUpdate() > 0;
        } catch (SQLException e) {
            throw new RuntimeException(e);
        }
    }

    public boolean addMoney(int userID, double amount) throws SQLException {
        String sql = """
                UPDATE players
                SET money = money + ?
                WHERE userid =  ?
                """;

        try (Connection connection = dataSource.getConnection();
        PreparedStatement preparedStatement = connection.prepareStatement(sql)) {
            preparedStatement.setDouble(1, amount);
            preparedStatement.setInt(2, userID);
            return preparedStatement.executeUpdate() > 0;
        }

    }

    public boolean removeMoney(int userID, double amount) throws SQLException {
        String sql = """
                UPDATE players
                SET money = money - ?
                WHERE userid =  ?
                """;

        try (Connection connection = dataSource.getConnection();
             PreparedStatement preparedStatement = connection.prepareStatement(sql)) {
            preparedStatement.setDouble(1, amount);
            preparedStatement.setInt(2, userID);
            return preparedStatement.executeUpdate() > 0;
        }

    }

    public boolean addEXP(int userID, double amount) throws SQLException {
        String sql = """
                UPDATE players
                SET exp = exp + ?
                WHERE userid = ?
                """;

        try (Connection connection = dataSource.getConnection();
        PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setInt(2, userID);
            statement.setDouble(1, amount);
            return statement.executeUpdate() > 0;
        }
    }

    public boolean removeEXP(int userID, double amount) throws SQLException {
        String sql = """
                UPDATE players
                SET exp = exp - ?
                WHERE userid = ?
                """;

        try (Connection connection = dataSource.getConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setInt(2, userID);
            statement.setDouble(1, amount);
            return statement.executeUpdate() > 0;
        }
    }

    public boolean resetEXP(int userID) throws SQLException {
        String sql = """
                UPDATE players
                SET exp = 0
                WHERE userid = ?
                """;

        try (Connection connection = dataSource.getConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setInt(1, userID);
            return statement.executeUpdate() > 0;
        }
    }


}
