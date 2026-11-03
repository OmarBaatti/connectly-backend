package com.connectly.chat;

/**
 * The message a reply answers, shown above it: who wrote it and its first words. When that message has since been
 * deleted only its id and the flag remain, so deleting something really removes what was said.
 */
public record ReplyPreview(Long id, String authorName, String excerpt, boolean deleted) {

    /** The longest quoted start of a message. */
    static final int EXCERPT_CHARS = 120;

    static ReplyPreview of(Message target) {
        if (target == null) {
            return null;
        }
        if (target.isDeleted()) {
            return new ReplyPreview(target.getId(), null, null, true);
        }
        String text = target.getContent().replaceAll("\\s+", " ").trim();
        String excerpt = text.length() <= EXCERPT_CHARS ? text : text.substring(0, EXCERPT_CHARS - 1).stripTrailing() + "…";
        return new ReplyPreview(target.getId(), target.getSender().getUsername(), excerpt, false);
    }
}
