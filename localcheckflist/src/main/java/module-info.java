module com.checkflist {
    requires javafx.controls;
    requires transitive javafx.graphics;
    requires java.net.http;
    requires java.prefs;
    requires java.sql;

    exports com.checkflist;
    exports com.checkflist.model;
    exports com.checkflist.service;
    exports com.checkflist.ui;
}
