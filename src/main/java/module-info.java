module org.project.quoridor {
    requires javafx.controls;
    requires javafx.fxml;
    requires javafx.web;

    requires org.controlsfx.controls;
    requires net.synedra.validatorfx;
    requires org.kordamp.ikonli.javafx;
    requires eu.hansolo.tilesfx;

    opens org.project.quoridor to javafx.fxml;
    exports org.project.quoridor;
    exports org.project.quoridor.model;
    exports org.project.quoridor.rules;
    exports org.project.quoridor.ai;
    exports org.project.quoridor.ui;
}