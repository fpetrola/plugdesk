package dev.plugdesk.app;

/**
 * The menu where whatever plays the role it is on goes, and where what a plugin not yet here offers of it waits. Here
 * and not on the desk, so that a kind of thing the application's model owns can say it without knowing of windows.
 */
@java.lang.annotation.Retention(java.lang.annotation.RetentionPolicy.RUNTIME)
@java.lang.annotation.Target(java.lang.annotation.ElementType.TYPE)
public @interface Goes {
  String value();
}
