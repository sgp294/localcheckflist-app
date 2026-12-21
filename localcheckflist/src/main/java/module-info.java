module com.checkflist {
    requires javafx.controls;
    requires javafx.fxml;
    requires transitive javafx.graphics;
    requires java.net.http;
    requires java.prefs;
    requires java.sql;

    opens com.checkflist to javafx.fxml;
    opens com.checkflist.ui to javafx.fxml;

    exports com.checkflist;
    exports com.checkflist.model;
    exports com.checkflist.service;
    exports com.checkflist.ui;
}
