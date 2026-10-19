module com.checklist {
    requires javafx.controls;
    requires javafx.fxml;
    requires java.sql;

    opens com.checklist to javafx.fxml;
    exports com.checklist;
}