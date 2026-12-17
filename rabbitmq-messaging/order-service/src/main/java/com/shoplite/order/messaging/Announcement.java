package com.shoplite.order.messaging;

/** A broadcast notice. Every service that has a queue on the fanout exchange receives it. */
public record Announcement(String message, String sentBy) {}
