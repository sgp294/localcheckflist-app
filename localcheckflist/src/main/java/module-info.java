module com.checkflist {
    requires javafx.controls;
    requires javafx.fxml;
    requires transitive javafx.graphics;
    requires java.sql;

    opens com.checkflist to javafx.fxml;
    exports com.checkflist;
}