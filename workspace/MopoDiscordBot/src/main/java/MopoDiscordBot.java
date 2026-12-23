import managers.DatabaseManager;
import net.dv8tion.jda.api.JDA;
import net.dv8tion.jda.api.JDABuilder;

import javax.xml.crypto.Data;
import java.io.File;
import java.sql.SQLException;

public class MopoDiscordBot {

    public static final File FOLDER = new File("Data");

    public static void main(String[] args) {
        JDA api = JDABuilder.createDefault("MTU4NDU3ODU5NzM0MjE1ODk0OQ.G75GgV.067uKjpnhDrIatlOZjtx9lpLjEShNwcgocxELE").build();
        DatabaseManager databaseManager = new DatabaseManager(FOLDER);
        try {
            databaseManager.createTable();
        } catch (SQLException e) {
            throw new RuntimeException(e);
        }
    }

}
