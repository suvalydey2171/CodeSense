package io.github.suvalydey2171.codesense.parser.java;

import com.github.javaparser.ast.Node;
import com.github.javaparser.ast.body.MethodDeclaration;
import com.github.javaparser.ast.body.VariableDeclarator;
import com.github.javaparser.ast.expr.*;
import com.github.javaparser.ast.stmt.*;
import io.github.suvalydey2171.codesense.core.*;

import java.util.*;
import java.util.regex.Pattern;

/** Narrow structural rules. Unsupported recurrences fall back to cycle detection. */
final class Patterns {
    private static Cost term(String dimension, int power, int log) {
        Variable variable = new Variable(dimension);
        return Cost.of(new Monomial(Map.of(variable, power), Map.of(variable, log)));
    }

    private static String compact(Node node) {
        return node.toString().replaceAll("\\s+", "");
    }

    static Cost library(MethodCallExpr call, MethodDeclaration method, List<String> notes) {
        String scope = call.getScope().orElseThrow().toString();
        String name = call.getNameAsString();
        boolean sort = Set.of("Arrays", "Collections", "java.util.Arrays", "java.util.Collections").contains(scope)
                && name.equals("sort") && call.getArguments().size() == 1;
        String receiver = sort ? call.getArgument(0).toString() : scope;
        var parameter = method.getParameters().stream().filter(p -> p.getNameAsString().equals(receiver)).findFirst();
        if (parameter.isEmpty()) return Cost.unknown();
        String type = parameter.get().getTypeAsString().replace("java.util.", "").split("<")[0];
        boolean list = Set.of("List", "ArrayList", "LinkedList", "Collection").contains(type);
        Cost cost;
        if (sort && (list || type.endsWith("[]"))) cost = term(receiver, 1, 1);
        else if (list && name.equals("contains")) cost = term(receiver, 1, 0);
        else if (list && name.equals("get")) cost = type.equals("ArrayList") ? Cost.one() : term(receiver, 1, 0);
        else if (list && name.equals("size") || type.equals("String") && Set.of("length", "charAt").contains(name))
            cost = Cost.one();
        else if (Set.of("HashMap", "HashSet").contains(type) && Set.of("get", "contains", "containsKey").contains(name))
            cost = term(receiver, 1, 0);
        else return Cost.unknown();
        String note = "Library model " + type + "." + name + " = O(" + cost + "), assuming constant element operations";
        if (!notes.contains(note)) notes.add(note);
        return cost;
    }

    private static boolean loop(Node node) {
        return node instanceof ForStmt || node instanceof WhileStmt || node instanceof ForEachStmt || node instanceof DoStmt;
    }

    static boolean insideLoop(Node node) {
        for (Node p = node.getParentNode().orElse(null); p != null; p = p.getParentNode().orElse(null))
            if (loop(p)) return true;
        return false;
    }

    private static String location(Node n) {
        return n.getBegin().map(p -> " line " + p.line).orElse("");
    }

    private static boolean growingString(AssignExpr assignment, MethodDeclaration method) {
        if (!insideLoop(assignment) || !assignment.getTarget().isNameExpr()) return false;
        String name = assignment.getTarget().asNameExpr().getNameAsString();
        boolean string = method.findAll(VariableDeclarator.class).stream().anyMatch(v ->
                v.getTypeAsString().equals("String") && v.getNameAsString().equals(name) && !insideLoop(v))
                || method.getParameters().stream().anyMatch(p -> p.getTypeAsString().equals("String")
                && p.getNameAsString().equals(name));
        if (!string) return false;
        if (assignment.getOperator() == AssignExpr.Operator.PLUS) return true;
        return assignment.getOperator() == AssignExpr.Operator.ASSIGN
                && assignment.getValue().findAll(BinaryExpr.class).stream()
                .anyMatch(b -> b.getOperator() == BinaryExpr.Operator.PLUS
                        && b.findAll(NameExpr.class).stream().anyMatch(n -> n.getNameAsString().equals(name)));
    }

    static boolean hasStringGrowth(MethodDeclaration method) {
        return method.findAll(AssignExpr.class).stream().anyMatch(a -> growingString(a, method));
    }

    static boolean literalAppendLoop(BlockStmt body) {
        if (body.getStatements().size() != 3 || !body.getStatement(0).isExpressionStmt()
                || !body.getStatement(1).isForStmt() || !body.getStatement(2).isReturnStmt()) return false;
        var init = body.getStatement(0).asExpressionStmt().getExpression();
        if (!(init instanceof VariableDeclarationExpr declaration) || declaration.getVariables().size() != 1) return false;
        var string = declaration.getVariable(0);
        if (!string.getTypeAsString().equals("String") || string.getInitializer().filter(Expression::isStringLiteralExpr).isEmpty())
            return false;
        String name = string.getNameAsString();
        if (!body.getStatement(2).asReturnStmt().getExpression().map(Object::toString).orElse("").equals(name)) return false;
        Statement step = body.getStatement(1).asForStmt().getBody();
        if (step.isBlockStmt() && step.asBlockStmt().getStatements().size() == 1) step = step.asBlockStmt().getStatement(0);
        if (!step.isExpressionStmt() || !(step.asExpressionStmt().getExpression() instanceof AssignExpr assign)
                || !assign.getTarget().toString().equals(name)) return false;
        Expression suffix = assign.getValue();
        if (assign.getOperator() == AssignExpr.Operator.ASSIGN && suffix instanceof BinaryExpr sum
                && sum.getOperator() == BinaryExpr.Operator.PLUS && sum.getLeft().toString().equals(name))
            suffix = sum.getRight();
        return suffix.isStringLiteralExpr() && !suffix.asStringLiteralExpr().asString().isEmpty();
    }

    static List<String> findings(MethodDeclaration method) {
        List<String> notes = new ArrayList<>();
        for (MethodCallExpr call : method.findAll(MethodCallExpr.class)) {
            if (!insideLoop(call)) continue;
            if (call.getNameAsString().equals("contains") && call.getScope().isPresent()
                    && method.getParameters().stream().anyMatch(p -> p.getNameAsString().equals(call.getScope().get().toString())
                    && p.getTypeAsString().contains("List")))
                notes.add("LIST_SCAN [medium]" + location(call) + " Repeated membership scans. Index stable values in a HashSet if equality permits. Costs extra memory.");
            if (call.getNameAsString().equals("sort") && call.getScope().map(Object::toString).orElse("").matches("(java\\.util\\.)?(Arrays|Collections)"))
                notes.add("REPEAT_SORT [high]" + location(call) + " Sorting per iteration. Sort once only if the data and ordering stay unchanged.");
        }
        for (AssignExpr a : method.findAll(AssignExpr.class)) {
            if (growingString(a, method))
                notes.add("STRING_COPY [medium]" + location(a) + " Growing strings copy prior content. Use StringBuilder if intermediate values need not be immutable.");
        }
        if (method.findAll(ReturnStmt.class).stream().anyMatch(Patterns::insideLoop) || !method.findAll(BreakStmt.class).isEmpty())
            notes.add("Early exit can reduce observed work on some distributions.");
        return notes;
    }

    record Bound(Cost time, Cost space) { }

    static Optional<Bound> bound(MethodDeclaration method, List<String> notes) {
        BlockStmt body = method.getBody().orElseThrow();
        var calls = body.findAll(MethodCallExpr.class);
        var self = calls.stream().filter(c -> c.getNameAsString().equals(method.getNameAsString())
                && c.getScope().map(Expression::isThisExpr).orElse(true)).toList();
        if (self.isEmpty()) return amortized(method, body, notes);
        Optional<Bound> cached = memoized(method, body);
        if (cached.isPresent()) {
            notes.add("Memoized recurrence: at most n indexed states and linear call depth. Assumes a valid, initialized cache.");
            return cached;
        }
        if (self.size() > 1 && self.stream().anyMatch(c -> compact(c).contains("-"))) {
            boolean cache = body.findAll(AssignExpr.class).stream().anyMatch(a -> a.getTarget().isArrayAccessExpr()
                    && body.findAll(IfStmt.class).stream().anyMatch(i -> compact(i.getCondition()).contains(compact(a.getTarget()))
                    && i.getThenStmt().findFirst(ReturnStmt.class).isPresent()));
            notes.add(cache ? "Possible memoization: cache guard and indexed write. State count unverified."
                    : "OVERLAP [medium] Recursive calls may repeat states. Cache pure results if the additional memory fits.");
        }
        if (method.getParameters().size() != 1 || self.size() != calls.size() || self.size() > 2
                || self.stream().anyMatch(c -> c.getArguments().size() != 1 || insideLoop(c))
                || body.findFirst(Node.class, n -> loop(n) && !(n instanceof ForStmt)).isPresent()
                || !body.findAll(ArrayCreationExpr.class).isEmpty() || !body.findAll(ObjectCreationExpr.class).isEmpty())
            return Optional.empty();
        String n = method.getParameter(0).getNameAsString();
        if (body.findAll(AssignExpr.class).stream().anyMatch(a -> compact(a.getTarget()).equals(n))) return Optional.empty();
        if (body.getStatements().isEmpty() || !body.getStatement(0).isIfStmt()) return Optional.empty();
        IfStmt guard = body.getStatement(0).asIfStmt();
        Statement base = guard.getThenStmt();
        if (base.isBlockStmt() && base.asBlockStmt().getStatements().size() == 1) base = base.asBlockStmt().getStatement(0);
        if (!compact(guard.getCondition()).matches(Pattern.quote(n) + "(<=1|<2|<=0|<1|==0)")
                || !base.isReturnStmt() || base.findFirst(MethodCallExpr.class).isPresent())
            return Optional.empty();
        var loops = body.findAll(ForStmt.class);
        if (loops.size() > 1 || !loops.isEmpty() && !compact(loops.getFirst()).matches(
                "for\\(int(\\w+)=0;\\1<" + Pattern.quote(n) + ";\\1\\+\\+\\).*")) return Optional.empty();
        if (body.findAll(UnaryExpr.class).stream().anyMatch(u -> compact(u.getExpression()).equals(n))) return Optional.empty();
        if (!loops.isEmpty()) {
            ForStmt loop = loops.getFirst();
            var variable = loop.getInitialization().get(0).asVariableDeclarationExpr().getVariable(0).getNameAsString();
            if (loop.getBody().findAll(AssignExpr.class).stream().anyMatch(a -> compact(a.getTarget()).equals(variable))
                    || loop.getBody().findAll(UnaryExpr.class).stream().anyMatch(u -> compact(u.getExpression()).equals(variable)))
                return Optional.empty();
        }
        if (self.stream().allMatch(c -> compact(c.getArgument(0)).equals(n + "/2"))) {
            notes.add("Master theorem upper bound: " + self.size() + " half-size call(s) per level.");
            boolean single = self.size() == 1;
            Cost time;
            if (loops.isEmpty()) time = single ? term(n, 0, 1) : term(n, 1, 0);
            else time = single ? term(n, 1, 0) : term(n, 1, 1);
            return Optional.of(new Bound(time, term(n, 0, 1)));
        }
        if (self.size() == 1 && compact(self.getFirst().getArgument(0)).equals(n + "-1")) {
            notes.add("Unit decrement recursion with a base case.");
            return Optional.of(new Bound(term(n, loops.isEmpty() ? 1 : 2, 0), term(n, 1, 0)));
        }
        return Optional.empty();
    }

    // Require the same cache cell in the guard, return and write, and a shared cache in both calls.
    private static Optional<Bound> memoized(MethodDeclaration method, BlockStmt body) {
        if (method.getParameters().size() != 2 || !method.getParameter(1).getType().isArrayType()
                || body.getStatements().size() != 3 || !body.getStatement(0).isIfStmt()
                || !body.getStatement(1).isIfStmt() || !body.getStatement(2).isReturnStmt()) return Optional.empty();
        String name = method.getParameter(0).getNameAsString();
        String n = Pattern.quote(name);
        String cache = Pattern.quote(method.getParameter(1).getNameAsString());
        String cell = cache + "\\[" + n + "\\]";
        String call = Pattern.quote(method.getNameAsString()) + "\\(" + n + "-";
        String suffix = "," + cache + "\\)";
        if (!compact(body.getStatement(0)).matches("if\\(" + n + "(<=1|<2)\\)return" + n + ";")
                || !compact(body.getStatement(1)).matches("if\\(" + cell + "!=-1\\)return" + cell + ";")
                || !compact(body.getStatement(2)).matches("return" + cell + "=" + call + "1" + suffix
                        + "\\+" + call + "2" + suffix + ";")) return Optional.empty();
        Cost linear = term(name, 1, 0);
        return Optional.of(new Bound(linear, linear));
    }

    private static Optional<Bound> amortized(MethodDeclaration method, BlockStmt body, List<String> notes) {
        if (method.getParameters().isEmpty() || !method.getParameter(0).getType().isArrayType()) return Optional.empty();
        String name = method.getParameter(0).getNameAsString();
        String a = Pattern.quote(name);
        String code = compact(body).replaceAll("\\{(\\w+(?:\\+\\+|--|\\.pop\\(\\));)\\}", "$1");
        // Full-body matches keep resets, hidden work and extra control paths out.
        String end = "return\\w+;\\}";
        String scan = "for\\(int(\\w+)=0;\\2<" + a + "\\.length;\\2\\+\\+\\)\\{";
        String pattern;
        if (code.matches("\\{int(\\w+)=0;int(\\w+)=" + a + "\\.length-1;while\\(\\1<\\2\\)\\{if\\([^{};()]+\\)\\1\\+\\+;else\\2--;\\}" + end))
            pattern = "Two pointers converge by one position per step";
        else if (code.matches("\\{int(\\w+)=0;" + scan + "while\\(\\1<\\2&&[^{};()]+\\)\\1\\+\\+;\\}" + end))
            pattern = "Sliding window left boundary never resets";
        else if (code.matches("\\{(?:Deque|ArrayDeque)<Integer>(\\w+)=newArrayDeque<>\\(\\);" + scan
                + "while\\(!\\1\\.isEmpty\\(\\)&&\\1\\.peek\\(\\)[<>]=?" + a + "\\[\\2\\]\\)\\1\\.pop\\(\\);\\1\\.push\\(" + a + "\\[\\2\\]\\);\\}return\\1\\.size\\(\\);\\}"))
            pattern = "Monotonic stack pops each pushed item at most once";
        else return Optional.empty();
        if (body.findAll(IfStmt.class).stream().anyMatch(i -> compact(i.getCondition()).matches(".*(\\+\\+|--|=[^=]).*"))
                || body.findAll(WhileStmt.class).stream().anyMatch(w -> compact(w.getCondition()).matches(".*(\\+\\+|--).*"))
                || !body.findAll(AssignExpr.class).isEmpty()) return Optional.empty();
        notes.add("Amortized bound: " + pattern);
        Cost linear = term(name, 1, 0);
        return Optional.of(new Bound(linear, body.findFirst(ObjectCreationExpr.class).isPresent() ? linear : Cost.one()));
    }
}
