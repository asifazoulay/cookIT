package com.example.cookit_p.model;

import com.google.firebase.firestore.DocumentId;

public class User {
    @DocumentId
    private String uid;
    private String displayName;

    public User() {}

    public User(String displayName) {
        this.displayName = displayName;
    }

    public String getUid() { return uid; }
    public void setUid(String uid) { this.uid = uid; }

    public String getDisplayName() { return displayName; }
    public void setDisplayName(String displayName) { this.displayName = displayName; }
}
