package io.github.suvalydey2171.codesense.parser.java;

import com.github.javaparser.JavaParser;
import com.github.javaparser.ParseResult;
import com.github.javaparser.ParserConfiguration;
import com.github.javaparser.ast.Node;
import com.github.javaparser.ast.CompilationUnit;
import com.github.javaparser.ast.body.MethodDeclaration;
import com.github.javaparser.ast.expr.AssignExpr;
import com.github.javaparser.ast.expr.BinaryExpr;
import com.github.javaparser.ast.expr.EnclosedExpr;
import com.github.javaparser.ast.expr.Expression;
import com.github.javaparser.ast.expr.FieldAccessExpr;
import com.github.javaparser.ast.expr.IntegerLiteralExpr;
import com.github.javaparser.ast.expr.MethodCallExpr;
import com.github.javaparser.ast.expr.NameExpr;
import com.github.javaparser.ast.expr.UnaryExpr;
import com.github.javaparser.ast.stmt.BlockStmt;
import com.github.javaparser.ast.stmt.BreakStmt;
import com.github.javaparser.ast.stmt.DoStmt;
import com.github.javaparser.ast.stmt.ExpressionStmt;
import com.github.javaparser.ast.stmt.ForStmt;
import com.github.javaparser.ast.stmt.ForEachStmt;
import com.github.javaparser.ast.stmt.IfStmt;
import com.github.javaparser.ast.stmt.ReturnStmt;
import com.github.javaparser.ast.stmt.Statement;
import com.github.javaparser.ast.stmt.WhileStmt;
import com.github.javaparser.symbolsolver.JavaSymbolSolver;
import com.github.javaparser.symbolsolver.resolution.typesolvers.ReflectionTypeSolver;
import io.github.suvalydey2171.codesense.core.Cost;
import io.github.suvalydey2171.codesense.core.Monomial;
import io.github.suvalydey2171.codesense.core.Variable;
import io.github.suvalydey2171.codesense.core.ir.Block;
import io.github.suvalydey2171.codesense.core.ir.Call;
import io.github.suvalydey2171.codesense.core.ir.Conditional;
import io.github.suvalydey2171.codesense.core.ir.IterationBound;
import io.github.suvalydey2171.codesense.core.ir.Loop;
import io.github.suvalydey2171.codesense.core.ir.LoopHeader;
import io.github.suvalydey2171.codesense.core.ir.Operation;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/** Parses Java source and estimates a deliberately small, explainable subset. */
public final class JavaSourceAnalyzer {
    public MethodAnalysis analyze(Path sourceFile, String methodName) throws Exception {
        return analyze(java.nio.file.Files.readString(sourceFile), methodName);
    }

    public MethodAnalysis analyze(String source, String methodName) {
        ParserConfiguration configuration = new ParserConfiguration()
                .setLanguageLevel(ParserConfiguration.LanguageLevel.BLEEDING_EDGE)
                .setSymbolResolver(new JavaSymbolSolver(new ReflectionTypeSolver()));
        ParseResult<CompilationUnit> parsed = new JavaParser(configuration).parse(source);
        if (!parsed.isSuccessful() || parsed.getResult().isEmpty()) {
            throw new IllegalArgumentException("Could not parse Java source: " + parsed.getProblems());
        }
        List<MethodDeclaration> matches = parsed.getResult().orElseThrow()
                .findAll(MethodDeclaration.class).stream()
                .filter(method -> method.getNameAsString().equals(methodName) && method.getBody().isPresent())
                .toList();
        if (matches.isEmpty()) throw new IllegalArgumentException("No method with a body named '" + methodName + "'");
        if (matches.size() > 1) {
            throw new IllegalArgumentException("Method name '" + methodName + "' is overloaded; choose an unambiguous name for now");
        }

        MethodDeclaration method = matches.getFirst();
        Context context = new Context();
        method.getParameters().forEach(parameter -> context.dimensions.put(parameter.getNameAsString(),
                new Variable(parameter.getNameAsString())));
        BlockStmt body = method.getBody().orElseThrow();
        Block ir = lowerBlock(body, context);
        Cost cost = costBlock(body, context);
        AnalysisStatus status = cost.isUnknown()
                ? (context.recognizedStructure ? AnalysisStatus.PARTIAL : AnalysisStatus.UNKNOWN)
                : context.partial ? AnalysisStatus.PARTIAL : AnalysisStatus.ANALYZED;
        return new MethodAnalysis(methodName, method.getDeclarationAsString(false, false, false),
                cost, status, context.notes, ir);
    }

    private Block lowerBlock(BlockStmt source, Context context) {
        List<io.github.suvalydey2171.codesense.core.ir.Statement> statements = new ArrayList<>();
        for (Statement statement : source.getStatements()) statements.add(lowerStatement(statement, context));
        return new Block(statements);
    }

    private io.github.suvalydey2171.codesense.core.ir.Statement lowerStatement(Statement statement, Context context) {
        if (statement.isBlockStmt()) return lowerBlock(statement.asBlockStmt(), context);
        if (statement.isForStmt()) {
            context.recognizedStructure = true;
            ForStmt loop = statement.asForStmt();
            Optional<IterationBound> bound = iterationBound(loop, context);
            String induction = inductionVariable(loop);
            Cost previousSize = induction == null ? null : context.inductionBounds.get(induction);
            if (induction != null && bound.isPresent() && !bound.orElseThrow().cost().isUnknown()) {
                context.inductionBounds.put(induction, bound.orElseThrow().cost());
            }
            Variable previous = induction == null ? null : context.dimensions.get(induction);
            Variable inferred = induction == null ? null : loopDimension(loop, context);
            if (induction != null && inferred != null) context.dimensions.put(induction, inferred);
            Block body = lowerBody(loop.getBody(), context);
            restoreDimension(context, induction, previous);
            restoreInductionBound(context, induction, previousSize);
            return new Loop(body, bound, hasEarlyExit(loop.getBody(), loop), loopHeader(loop));
        }
        if (statement.isForEachStmt()) {
            ForEachStmt loop = statement.asForEachStmt();
            context.recognizedStructure = true;
            return new Loop(lowerBody(loop.getBody(), context), Optional.empty(), hasEarlyExit(loop.getBody(), loop));
        }
        if (statement.isWhileStmt()) {
            context.recognizedStructure = true;
            WhileStmt loop = statement.asWhileStmt();
            Optional<IterationBound> bound = whileBound();
            return new Loop(lowerBody(loop.getBody(), context), bound, hasEarlyExit(loop.getBody(), loop));
        }
        if (statement.isDoStmt()) {
            context.recognizedStructure = true;
            DoStmt loop = statement.asDoStmt();
            Optional<IterationBound> bound = whileBound();
            return new Loop(lowerBody(loop.getBody(), context), bound, hasEarlyExit(loop.getBody(), loop));
        }
        if (statement.isIfStmt()) {
            context.recognizedStructure = true;
            IfStmt branch = statement.asIfStmt();
            Block thenBlock = lowerBody(branch.getThenStmt(), context);
            Optional<Block> elseBlock = branch.getElseStmt().map(s -> lowerBody(s, context));
            return new Conditional(branch.getCondition().toString(), thenBlock, elseBlock);
        }
        if (statement.isExpressionStmt()) {
            ExpressionStmt expression = statement.asExpressionStmt();
            List<MethodCallExpr> calls = expression.getExpression().findAll(MethodCallExpr.class);
            if (!calls.isEmpty()) {
                List<io.github.suvalydey2171.codesense.core.ir.Statement> callNodes = calls.stream()
                        .map(this::lowerCall).map(call -> (io.github.suvalydey2171.codesense.core.ir.Statement) call)
                        .toList();
                return callNodes.size() == 1 ? callNodes.getFirst() : new Block(callNodes);
            }
        }
        return new Operation(Operation.Kind.WORK, statement.getClass().getSimpleName());
    }

    private Call lowerCall(MethodCallExpr call) {
        String target = call.getScope().map(scope -> scope + ".").orElse("") + call.getNameAsString();
        return new Call(target, call.getArguments().stream().map(Expression::toString).toList());
    }

    private Block lowerBody(Statement body, Context context) {
        if (body.isBlockStmt()) return lowerBlock(body.asBlockStmt(), context);
        return new Block(List.of(lowerStatement(body, context)));
    }

    private Cost costBlock(BlockStmt block, Context context) {
        Cost total = Cost.sumOf(List.of());
        for (Statement statement : block.getStatements()) total = total.add(costStatement(statement, context));
        return total;
    }

    private Cost costStatement(Statement statement, Context context) {
        if (statement.isBlockStmt()) return costBlock(statement.asBlockStmt(), context);
        if (statement.isForStmt()) {
            context.recognizedStructure = true;
            ForStmt loop = statement.asForStmt();
            Optional<IterationBound> bound = iterationBound(loop, context);
            String induction = inductionVariable(loop);
            Cost previousSize = induction == null ? null : context.inductionBounds.get(induction);
            if (induction != null && bound.isPresent() && !bound.orElseThrow().cost().isUnknown()) {
                context.inductionBounds.put(induction, bound.orElseThrow().cost());
            }
            Variable previous = induction == null ? null : context.dimensions.get(induction);
            Variable inferred = induction == null ? null : loopDimension(loop, context);
            if (induction != null && inferred != null) context.dimensions.put(induction, inferred);
            Cost body = costBody(loop.getBody(), context);
            restoreDimension(context, induction, previous);
            restoreInductionBound(context, induction, previousSize);
            return loopCost(bound, body, loopBoundDescription(loop), context);
        }
        if (statement.isForEachStmt()) {
            ForEachStmt loop = statement.asForEachStmt();
            context.recognizedStructure = true;
            costBody(loop.getBody(), context);
            context.partial("Could not establish an iteration bound for enhanced for loop");
            return Cost.unknown();
        }
        if (statement.isWhileStmt()) {
            context.recognizedStructure = true;
            WhileStmt loop = statement.asWhileStmt();
            return loopCost(whileBound(),
                    costBody(loop.getBody(), context), "while loop", context);
        }
        if (statement.isDoStmt()) {
            context.recognizedStructure = true;
            DoStmt loop = statement.asDoStmt();
            return loopCost(whileBound(),
                    costBody(loop.getBody(), context), "do-while loop", context);
        }
        if (statement.isIfStmt()) {
            context.recognizedStructure = true;
            IfStmt branch = statement.asIfStmt();
            if (branch.getCondition().findFirst(MethodCallExpr.class).isPresent()) {
                context.partial("Call cost in condition is unresolved: " + branch.getCondition());
                return Cost.unknown();
            }
            Cost thenCost = costStatement(branch.getThenStmt(), context);
            Cost elseCost = branch.getElseStmt().map(s -> costStatement(s, context)).orElse(Cost.one());
            return thenCost.max(elseCost);
        }
        if (statement.isExpressionStmt() && statement.asExpressionStmt().getExpression().findFirst(MethodCallExpr.class).isPresent()) {
            context.partial("Call cost is unresolved: " + statement.asExpressionStmt().getExpression());
            return Cost.unknown();
        }
        if (statement.isThrowStmt()) {
            context.partial("Throw path is not modeled at " + statement);
            return Cost.unknown();
        }
        if (statement.isReturnStmt() && statement.asReturnStmt().getExpression()
                .flatMap(expression -> expression.findFirst(MethodCallExpr.class)).isPresent()) {
            context.partial("Return call cost is unresolved: " + statement);
            return Cost.unknown();
        }
        if (statement.isSwitchStmt() || statement.isTryStmt() || statement.isSynchronizedStmt()) {
            context.partial("Control-flow construct is not modeled: " + statement.getClass().getSimpleName());
            return Cost.unknown();
        }
        // Declarations, assignments, returns, and simple control transfers are O(1).
        context.recognizedStructure = true;
        return Cost.one();
    }

    private Cost costBody(Statement body, Context context) {
        return body.isBlockStmt() ? costBlock(body.asBlockStmt(), context) : costStatement(body, context);
    }

    private Cost loopCost(Optional<IterationBound> bound, Cost body, String description, Context context) {
        if (bound.isEmpty() || bound.orElseThrow().cost().isUnknown()) {
            context.partial("Could not establish an iteration bound for " + description);
            return Cost.unknown();
        }
        // The loop condition/update themselves cost work even when the body is empty.
        return bound.orElseThrow().cost().multiply(body.add(Cost.one())).add(Cost.one());
    }

    private Optional<IterationBound> iterationBound(ForStmt loop, Context context) {
        Expression initial = null;
        String variable = inductionVariable(loop);
        for (Expression init : loop.getInitialization()) {
            if (init.isVariableDeclarationExpr() && init.asVariableDeclarationExpr().getVariables().size() == 1) {
                initial = init.asVariableDeclarationExpr().getVariable(0).getInitializer().orElse(null);
            } else if (init.isAssignExpr()) initial = init.asAssignExpr().getValue();
        }
        if (variable == null || loop.getCompare().isEmpty() || loop.getUpdate().size() != 1) return Optional.empty();
        Expression condition = loop.getCompare().orElseThrow();
        if (!condition.isBinaryExpr()) return Optional.empty();
        BinaryExpr compare = condition.asBinaryExpr();
        boolean variableLeft = compare.getLeft().toString().equals(variable);
        boolean variableRight = compare.getRight().toString().equals(variable);
        if (variableLeft == variableRight) return Optional.empty();
        Expression limit = variableLeft ? compare.getRight() : compare.getLeft();
        BinaryExpr.Operator operator = variableLeft ? compare.getOperator() : reverse(compare.getOperator());
        boolean increasing = operator == BinaryExpr.Operator.LESS || operator == BinaryExpr.Operator.LESS_EQUALS;
        boolean decreasing = operator == BinaryExpr.Operator.GREATER || operator == BinaryExpr.Operator.GREATER_EQUALS;
        if (!increasing && !decreasing) return Optional.empty();
        Expression update = loop.getUpdate().get(0);
        UpdateKind kind = updateKind(update, variable);
        if (kind == UpdateKind.NONE || (increasing && kind == UpdateKind.DECREMENT)
                || (decreasing && kind == UpdateKind.INCREMENT)) return Optional.empty();

        if (kind == UpdateKind.MULTIPLY) {
            if (!increasing || initial == null || !isPositiveLiteral(initial)) return Optional.empty();
            Variable dimension = dimension(limit, context);
            if (dimension == null) return Optional.empty();
            Cost logarithm = Cost.of(new Monomial(Map.of(), Map.of(dimension, 1)));
            return Optional.of(new IterationBound(logarithm, IterationBound.Evidence.STATIC));
        }
        if (initial == null || (increasing && !isNonNegativeLiteral(initial))) return Optional.empty();
        Expression sizeExpression = increasing ? limit : initial;
        Cost count = sizeCost(sizeExpression, context);
        return count.isUnknown() ? Optional.empty()
                : Optional.of(new IterationBound(count, IterationBound.Evidence.STATIC));
    }

    private String inductionVariable(ForStmt loop) {
        for (Expression init : loop.getInitialization()) {
            if (init.isVariableDeclarationExpr() && init.asVariableDeclarationExpr().getVariables().size() == 1) {
                return init.asVariableDeclarationExpr().getVariable(0).getNameAsString();
            }
            if (init.isAssignExpr()) return init.asAssignExpr().getTarget().toString();
        }
        return null;
    }

    private String loopBoundDescription(ForStmt loop) {
        String variable = inductionVariable(loop);
        if (variable != null && loop.getInitialization().size() == 1 && loop.getUpdate().size() == 1) {
            Expression init = loop.getInitialization().get(0);
            Expression initial = init.isVariableDeclarationExpr()
                    ? init.asVariableDeclarationExpr().getVariable(0).getInitializer().orElse(null)
                    : init.isAssignExpr() ? init.asAssignExpr().getValue() : null;
            if (initial != null && isZeroLiteral(initial)
                    && updateKind(loop.getUpdate().get(0), variable) == UpdateKind.MULTIPLY) {
                return "induction variable '" + variable + "' starts at zero and its multiplicative update never advances it";
            }
        }
        return "for loop " + loop;
    }

    private Optional<LoopHeader> loopHeader(ForStmt loop) {
        String variable = inductionVariable(loop);
        if (variable == null || loop.getCompare().isEmpty()) return Optional.empty();
        Optional<String> initialization = loop.getInitialization().stream()
                .filter(init -> init.toString().contains(variable)).map(Expression::toString).findFirst();
        Optional<String> update = loop.getUpdate().stream().map(Expression::toString).findFirst();
        LoopHeader.Monotonicity monotonicity = update.map(this::monotonicity)
                .orElse(LoopHeader.Monotonicity.UNKNOWN);
        return Optional.of(new LoopHeader(variable, initialization,
                loop.getCompare().orElseThrow().toString(), update, monotonicity));
    }

    private LoopHeader.Monotonicity monotonicity(String update) {
        if (update.contains("++") || update.matches(".*\\+=\\s*[1-9][0-9]*.*")) return LoopHeader.Monotonicity.INCREASING;
        if (update.contains("--") || update.matches(".*-=\\s*[1-9][0-9]*.*")) return LoopHeader.Monotonicity.DECREASING;
        if (update.contains("*=")) return LoopHeader.Monotonicity.MULTIPLICATIVE;
        return LoopHeader.Monotonicity.UNKNOWN;
    }

    private Variable loopDimension(ForStmt loop, Context context) {
        String variable = inductionVariable(loop);
        if (variable == null || loop.getCompare().isEmpty() || !loop.getCompare().orElseThrow().isBinaryExpr()) return null;
        BinaryExpr compare = loop.getCompare().orElseThrow().asBinaryExpr();
        Expression limit;
        if (compare.getLeft().toString().equals(variable)) limit = compare.getRight();
        else if (compare.getRight().toString().equals(variable)) limit = compare.getLeft();
        else return null;
        Variable dimension = dimension(limit, context);
        if (dimension != null) return dimension;
        for (Expression init : loop.getInitialization()) {
            Expression initial = init.isVariableDeclarationExpr()
                    ? init.asVariableDeclarationExpr().getVariable(0).getInitializer().orElse(null)
                    : init.isAssignExpr() ? init.asAssignExpr().getValue() : null;
            dimension = initial == null ? null : dimension(initial, context);
            if (dimension != null) return dimension;
        }
        return null;
    }

    private void restoreDimension(Context context, String variable, Variable previous) {
        if (variable == null) return;
        if (previous == null) context.dimensions.remove(variable);
        else context.dimensions.put(variable, previous);
    }

    private void restoreInductionBound(Context context, String variable, Cost previous) {
        if (variable == null) return;
        if (previous == null) context.inductionBounds.remove(variable);
        else context.inductionBounds.put(variable, previous);
    }

    private boolean isNonNegativeLiteral(Expression expression) {
        try { return Integer.parseInt(expression.toString()) >= 0; }
        catch (NumberFormatException ignored) { return false; }
    }

    private boolean isZeroLiteral(Expression expression) {
        try { return Integer.parseInt(expression.toString()) == 0; }
        catch (NumberFormatException ignored) { return false; }
    }

    private Optional<IterationBound> whileBound() {
        // Without proving the induction variable's value before this statement,
        // a matching condition and increment alone are not a sound bound.
        return Optional.empty();
    }

    private Cost sizeCost(Expression expression, Context context) {
        if (expression == null) return Cost.unknown();
        if (expression.isIntegerLiteralExpr()) return Cost.one();
        if (expression.isEnclosedExpr()) return sizeCost(expression.asEnclosedExpr().getInner(), context);
        if (expression.isBinaryExpr()) {
            BinaryExpr binary = expression.asBinaryExpr();
            if (binary.getOperator() == BinaryExpr.Operator.MULTIPLY) {
                return sizeCost(binary.getLeft(), context).multiply(sizeCost(binary.getRight(), context));
            }
            if (binary.getOperator() == BinaryExpr.Operator.PLUS) {
                return sizeCost(binary.getLeft(), context).add(sizeCost(binary.getRight(), context));
            }
            return Cost.unknown();
        }
        if (expression.isNameExpr()) {
            Cost inductionBound = context.inductionBounds.get(expression.asNameExpr().getNameAsString());
            if (inductionBound != null) return inductionBound;
        }
        Variable dimension = dimension(expression, context);
        return dimension == null ? Cost.unknown() : Cost.of(new Monomial(Map.of(dimension, 1), Map.of()));
    }

    private Variable dimension(Expression expression, Context context) {
        if (expression.isNameExpr()) return context.dimensions.get(expression.asNameExpr().getNameAsString());
        if (expression.isFieldAccessExpr()) {
            FieldAccessExpr field = expression.asFieldAccessExpr();
            if (field.getNameAsString().equals("length") && field.getScope().isNameExpr()) {
                return context.dimensions.get(field.getScope().asNameExpr().getNameAsString());
            }
        }
        if (expression.isMethodCallExpr()) {
            MethodCallExpr call = expression.asMethodCallExpr();
            if ((call.getNameAsString().equals("size") || call.getNameAsString().equals("length"))
                    && call.getScope().isPresent() && call.getScope().orElseThrow().isNameExpr()) {
                return context.dimensions.get(call.getScope().orElseThrow().asNameExpr().getNameAsString());
            }
        }
        return null;
    }

    private UpdateKind updateKind(Expression expression, String variable) {
        if (expression.isUnaryExpr() && expression.asUnaryExpr().getExpression().toString().equals(variable)) {
            return switch (expression.asUnaryExpr().getOperator()) {
                case PREFIX_INCREMENT, POSTFIX_INCREMENT -> UpdateKind.INCREMENT;
                case PREFIX_DECREMENT, POSTFIX_DECREMENT -> UpdateKind.DECREMENT;
                default -> UpdateKind.NONE;
            };
        }
        if (!expression.isAssignExpr()) return UpdateKind.NONE;
        AssignExpr assign = expression.asAssignExpr();
        if (!assign.getTarget().toString().equals(variable)) return UpdateKind.NONE;
        return switch (assign.getOperator()) {
            case PLUS -> isPositiveLiteral(assign.getValue()) ? UpdateKind.INCREMENT : UpdateKind.NONE;
            case MINUS -> isPositiveLiteral(assign.getValue()) ? UpdateKind.DECREMENT : UpdateKind.NONE;
            case MULTIPLY -> isGreaterThanOne(assign.getValue()) ? UpdateKind.MULTIPLY : UpdateKind.NONE;
            default -> UpdateKind.NONE;
        };
    }

    private boolean isGreaterThanOne(Expression expression) {
        try { return Integer.parseInt(expression.toString()) > 1; }
        catch (NumberFormatException ignored) { return false; }
    }

    private boolean isPositiveLiteral(Expression expression) {
        try { return Integer.parseInt(expression.toString()) > 0; }
        catch (NumberFormatException ignored) { return false; }
    }

    private BinaryExpr.Operator reverse(BinaryExpr.Operator operator) {
        return switch (operator) {
            case LESS -> BinaryExpr.Operator.GREATER;
            case LESS_EQUALS -> BinaryExpr.Operator.GREATER_EQUALS;
            case GREATER -> BinaryExpr.Operator.LESS;
            case GREATER_EQUALS -> BinaryExpr.Operator.LESS_EQUALS;
            default -> operator;
        };
    }

    private boolean hasEarlyExit(Statement body, Statement ownerLoop) {
        if (!body.findAll(ReturnStmt.class).isEmpty()) return true;
        for (BreakStmt breakStatement : body.findAll(BreakStmt.class)) {
            if (nearestLoopAncestor(breakStatement) == ownerLoop) return true;
        }
        return false;
    }

    private Node nearestLoopAncestor(BreakStmt breakStatement) {
        List<Node> ancestors = new ArrayList<>();
        breakStatement.findAncestor(ForStmt.class).ifPresent(ancestors::add);
        breakStatement.findAncestor(WhileStmt.class).ifPresent(ancestors::add);
        breakStatement.findAncestor(DoStmt.class).ifPresent(ancestors::add);
        return ancestors.stream().min(java.util.Comparator.comparingInt(candidate -> distanceTo(breakStatement, candidate)))
                .orElse(null);
    }

    private int distanceTo(Node node, Node ancestor) {
        int distance = 0;
        Node current = node;
        while (current != null && current != ancestor) {
            current = current.getParentNode().orElse(null);
            distance++;
        }
        return distance;
    }

    private enum UpdateKind { NONE, INCREMENT, DECREMENT, MULTIPLY }

    private static final class Context {
        private final Map<String, Variable> dimensions = new HashMap<>();
        private final Map<String, Cost> inductionBounds = new HashMap<>();
        private final List<String> notes = new ArrayList<>();
        private boolean partial;
        private boolean recognizedStructure;

        private void partial(String note) {
            partial = true;
            if (!notes.contains(note)) notes.add(note);
        }
    }
}
