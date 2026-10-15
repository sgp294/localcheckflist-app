module com.esmic {
    requires javafx.controls;
    requires javafx.fxml;

    opens com.esmic to javafx.fxml;
    exports com.esmic;
}
