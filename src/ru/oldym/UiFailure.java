package ru.oldym;

import java.io.IOException;

final class UiFailure extends IOException {
    private final int resource;
    private final Object[] args;
    UiFailure(int resource,Object... args){this.resource=resource;this.args=args;}
    int resourceId(){return resource;}
    String message(UiPrefs.Strings translations){
        return args.length==0?translations.text(resource):translations.text(resource,args);
    }
}
