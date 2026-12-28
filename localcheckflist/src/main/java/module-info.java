module com.checkflist {
    requires javafx.controls;
    requires transitive javafx.graphics;
    requires java.desktop;
    requires java.net.http;
    requires java.prefs;
    requires java.sql;
    requires org.xerial.sqlitejdbc;

    exports com.checkflist;
    exports com.checkflist.model;
    exports com.checkflist.service;
    exports com.checkflist.ui;
}
