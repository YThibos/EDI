import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;

class Lamps {

    public static void main(String[] arguments) throws SQLException {
        try (Connection database = DriverManager.getConnection("jdbc:sqlite:" + System.getenv("LAMPS_DATABASE"))) {
            database.createStatement().execute("create table if not exists lamp (name text primary key, lit integer not null) strict");
            switch (arguments[0]) {
                case "light" -> light(database, arguments[1]);
                case "show" -> show(database, arguments[1]);
                default -> throw new IllegalArgumentException("Lamps lights a lamp or shows it, not " + arguments[0] + ".");
            }
        }
    }

    private static void light(Connection database, String lamp) throws SQLException {
        try (var kept = database.prepareStatement("insert into lamp (name, lit) values (?, 0)")) {
            kept.setString(1, lamp);
            kept.execute();
        }
    }

    private static void show(Connection database, String lamp) throws SQLException {
        try (var read = database.prepareStatement("select lit from lamp where name = ?")) {
            read.setString(1, lamp);
            var row = read.executeQuery();
            IO.println(row.next() ? lamp + " is " + (row.getBoolean("lit") ? "lit" : "dark") : lamp + " is not here");
        }
    }
}
