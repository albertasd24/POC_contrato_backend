package com.gia.poccontratos.record;

public record HtmlSegment(Type type, String content) {
    public enum Type { TEXT, TABLE }
}
