package org.fogofwarlabs.sc4j.screnhanced.script.syntax;

import org.jetbrains.annotations.NotNull;

import java.util.List;

/**
 * Represents an expression in parentheses.
 */
public final class ParenthesizedNode extends SyntaxNode {
    private final @NotNull SyntaxNode expression;

    ParenthesizedNode(@NotNull SyntaxNode expression) {
        this.expression = expression;
    }

    /**
     * @return the expression inside the parentheses
     */
    public @NotNull SyntaxNode getExpression() {
        return this.expression;
    }


    @Override
    void addChildren(@NotNull List<SyntaxNode> children) {
        children.add(this.expression);
    }
}
