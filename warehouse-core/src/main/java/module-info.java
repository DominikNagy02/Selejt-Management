module hu.unideb.inf.core {
    requires transitive hu.unideb.inf.shared;
    requires transitive jakarta.validation;

    exports hu.unideb.inf.core.dto;
    exports hu.unideb.inf.core.enums;
    exports hu.unideb.inf.core.exception;

    opens hu.unideb.inf.core.dto;
}
