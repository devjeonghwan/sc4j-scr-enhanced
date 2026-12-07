package org.fogofwarlabs.sc4j.screnhanced.script.syntax;

import org.jetbrains.annotations.NotNull;

import java.util.List;

/**
 * Represents an empty statement {@code ;}.
 */
public final class EmptyNode extends SyntaxNode {
    EmptyNode() {
    }


    @Override
    void addChildren(@NotNull List<SyntaxNode> children) {
    }
}
