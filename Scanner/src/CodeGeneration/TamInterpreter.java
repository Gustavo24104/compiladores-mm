package CodeGeneration;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class TamInterpreter {

    private static final Set<String> PRIMS = Set.of(
            "add", "sub", "mult", "div", "mod", "neg",
            "lt", "le", "gt", "ge", "eq", "ne",
            "and", "or", "not",
            "putint", "puteol", "getint",
            "id", "succ", "pred"
    );

    private static final Pattern LABEL_PATTERN = Pattern.compile("^([A-Za-z_]\\w*):\\s*(.*)$");
    private static final Pattern INSTR_PATTERN = Pattern.compile("^(\\w+)(?:\\((\\w+)\\))?\\s*(.*)$");
    private static final Pattern OPERAND_PATTERN = Pattern.compile("^(-?\\w+)(?:\\[(\\w+)\\])?$");
    private static final Pattern INT_PATTERN = Pattern.compile("^-?\\d+$");

    public record TraceEntry(int step, int cp, int lb, int stackSize, List<Integer> stack) {}

    public record Result(
            String output,
            int steps,
            int maxStack,
            List<Integer> stack,
            List<TraceEntry> log
    ) {}

    private record Instruction(String op, String n, String d, String r) {}

    private record Program(List<Instruction> instructions, Map<String, Integer> labels) {}

    public Result run(String src) {
        return run(src, false, 100_000, (Scanner) null);
    }

    public Result run(String src, boolean trace, int maxSteps) {
        return run(src, trace, maxSteps, (Scanner) null);
    }

    public Result run(String src, boolean trace, int maxSteps, String input) {
        Scanner scanner = input != null ? new Scanner(input) : null;
        return run(src, trace, maxSteps, scanner);
    }

    public Result runFile(Path path) throws IOException {
        return runFile(path, false, 100_000);
    }

    public Result runFile(Path path, boolean trace, int maxSteps) throws IOException {
        return run(Files.readString(path), trace, maxSteps, (Scanner) null);
    }

    public Result run(String src, boolean trace, int maxSteps, Scanner inputScanner) {
        Program program = parse(src);
        List<Instruction> prog = program.instructions();
        Map<String, Integer> labels = program.labels();

        List<Integer> st = new ArrayList<>();
        int lb = 0;
        int cp = 0;
        StringBuilder out = new StringBuilder();
        int steps = 0;
        int maxST = 0;
        List<TraceEntry> log = new ArrayList<>();
        Scanner scanner = inputScanner;

        while (cp < prog.size()) {
            if (cp < 0) {
                throw new IllegalStateException("Endereco de instrucao invalido (CP=" + cp + ")");
            }

            Instruction ins = prog.get(cp);
            cp++;
            steps++;

            if ("HALT".equals(ins.op())) {
                break;
            }

            switch (ins.op()) {
                case "LOADL" -> st.add(requireInt(ins.d(), "d", ins));

                case "LOAD" -> {
                    int a = val(ins.d(), labels) + reg(ins.r(), lb, st);
                    int k = requireInt(ins.n(), "n", ins);
                    st.addAll(loadSlice(st, a, k));
                }

                case "LOADA" -> st.add(val(ins.d(), labels) + reg(ins.r(), lb, st));

                case "LOADI" -> {
                    int a = popInt(st);
                    int k = requireInt(ins.n(), "n", ins);
                    st.addAll(loadSlice(st, a, k));
                }

                case "STORE" -> {
                    int k = requireInt(ins.n(), "n", ins);
                    List<Integer> v = popN(st, k);
                    int a = val(ins.d(), labels) + reg(ins.r(), lb, st);
                    storeSlice(st, a, v);
                }

                case "STOREI" -> {
                    int a = popInt(st);
                    int k = requireInt(ins.n(), "n", ins);
                    List<Integer> v = popN(st, k);
                    storeSlice(st, a, v);
                }

                case "PUSH" -> {
                    int count = requireInt(ins.d(), "d", ins);
                    if (count < 0) {
                        throw new IllegalArgumentException("PUSH com quantidade negativa: " + count);
                    }
                    for (int i = 0; i < count; i++) {
                        st.add(null);
                    }
                }

                case "POP" -> {
                    int k = requireInt(ins.n(), "n", ins);
                    int dd = requireInt(ins.d(), "d", ins);
                    List<Integer> top = popN(st, k);
                    if (dd < 0 || st.size() < dd) {
                        throw new IllegalStateException(
                                "Stack underflow em POP: tentando remover " + dd + " de " + st.size()
                        );
                    }
                    st.subList(st.size() - dd, st.size()).clear();
                    st.addAll(top);
                }

                case "JUMP" -> cp = val(ins.d(), labels);

                case "JUMPIF" -> {
                    int v = popInt(st);
                    if (v == requireInt(ins.n(), "n", ins)) {
                        cp = val(ins.d(), labels);
                    }
                }

                case "CALL" -> {
                    if ("PB".equals(ins.r()) || (ins.d() != null && PRIMS.contains(ins.d()))) {
                        if ("getint".equals(ins.d()) && scanner == null) {
                            scanner = new Scanner(System.in);
                        }
                        prim(ins.d(), st, out, scanner);
                    } else {
                        int sl = ins.n() != null ? reg(ins.n(), lb, st) : 0;
                        int base = st.size();
                        st.add(sl);
                        st.add(lb);
                        st.add(cp);
                        lb = base;
                        cp = val(ins.d(), labels);
                    }
                }

                case "RETURN" -> {
                    int k = requireInt(ins.n(), "n", ins);
                    int dd = requireInt(ins.d(), "d", ins);
                    List<Integer> res = popN(st, k);
                    if (lb < 0 || lb + 2 >= st.size() || lb - dd < 0) {
                        throw new IllegalStateException(
                                "Registro de ativacao invalido em RETURN (LB=" + lb + ", d=" + dd + ")"
                        );
                    }
                    Integer ra = st.get(lb + 2);
                    Integer dl = st.get(lb + 1);
                    if (ra == null || dl == null) {
                        throw new IllegalStateException("Registro de ativacao corrompido em LB=" + lb);
                    }
                    st.subList(lb - dd, st.size()).clear();
                    lb = dl;
                    st.addAll(res);
                    cp = ra;
                }

                default -> throw new IllegalArgumentException("Instrucao desconhecida: " + ins.op());
            }

            if (cp < 0 || cp > prog.size()) {
                throw new IllegalStateException(
                        "Salto para endereco fora do programa (CP=" + cp + ", tamanho=" + prog.size() + ")"
                );
            }

            maxST = Math.max(maxST, st.size());
            if (trace) {
                log.add(new TraceEntry(
                        steps, cp, lb, st.size(),
                        Collections.unmodifiableList(new ArrayList<>(st))
                ));
            }
            if (steps > maxSteps) {
                throw new IllegalStateException(
                        "Limite de " + maxSteps + " passos excedido (possivel loop infinito)"
                );
            }
        }

        return new Result(out.toString(), steps, maxST, Collections.unmodifiableList(st), log);
    }

    private Program parse(String src) {
        List<String> lines = new ArrayList<>();
        Map<String, Integer> labels = new HashMap<>();

        String trimmed = src.strip();
        if (!trimmed.isEmpty()) {
            for (String raw : trimmed.split("\\R")) {
                int commentIdx = raw.indexOf(';');
                String t = (commentIdx >= 0 ? raw.substring(0, commentIdx) : raw).strip();
                if (t.isEmpty()) continue;

                while (true) {
                    Matcher m = LABEL_PATTERN.matcher(t);
                    if (m.matches() && !"LOADL".equals(m.group(1))) {
                        labels.put(m.group(1), lines.size());
                        t = m.group(2).strip();
                        if (t.isEmpty()) break;
                    } else {
                        break;
                    }
                }
                if (!t.isEmpty()) {
                    lines.add(t);
                }
            }
        }

        List<Instruction> prog = new ArrayList<>(lines.size());
        for (String t : lines) {
            Matcher m = INSTR_PATTERN.matcher(t);
            if (!m.matches()) {
                throw new IllegalArgumentException("Instrucao invalida: " + t);
            }
            String op = m.group(1);
            String n = m.group(2);
            String rest = m.group(3).strip();
            String d = null;
            String r = null;

            if (!rest.isEmpty()) {
                Matcher mm = OPERAND_PATTERN.matcher(rest);
                if (!mm.matches()) {
                    throw new IllegalArgumentException("Operando invalido em \"" + t + "\": " + rest);
                }
                d = mm.group(1);
                r = mm.group(2);
            }
            prog.add(new Instruction(op, n, d, r));
        }

        return new Program(prog, labels);
    }

    private int val(String x, Map<String, Integer> labels) {
        if (x == null) return 0;
        if (INT_PATTERN.matcher(x).matches()) {
            return Integer.parseInt(x);
        }
        Integer addr = labels.get(x);
        if (addr == null) {
            throw new IllegalArgumentException("Rotulo nao encontrado: " + x);
        }
        return addr;
    }

    private int reg(String r, int lb, List<Integer> st) {
        if (r == null || "SB".equals(r) || "CB".equals(r)) return 0;
        if ("LB".equals(r)) return lb;
        if ("ST".equals(r)) return st.size();
        if (r.startsWith("L") && r.length() > 1) {
            int k = Integer.parseInt(r.substring(1));
            int b = lb;
            for (int i = 0; i < k; i++) {
                if (b < 0 || b >= st.size()) {
                    throw new IllegalStateException("Endereco fora da pilha ao resolver " + r + " em " + b);
                }
                Integer nextBase = st.get(b);
                if (nextBase == null) {
                    throw new IllegalStateException("Elo estatico nulo ao resolver " + r + " em " + b);
                }
                b = nextBase;
            }
            return b;
        }
        throw new IllegalArgumentException("Registrador desconhecido: " + r);
    }

    private void prim(String p, List<Integer> st, StringBuilder out, Scanner scanner) {
        switch (p) {
            case "add", "sub", "mult", "div", "mod", "lt", "le", "gt", "ge", "and", "or" -> {
                int b = popInt(st);
                int a = popInt(st);
                int res = switch (p) {
                    case "add" -> a + b;
                    case "sub" -> a - b;
                    case "mult" -> a * b;
                    case "div" -> a / b;
                    case "mod" -> a % b;
                    case "lt" -> a < b ? 1 : 0;
                    case "le" -> a <= b ? 1 : 0;
                    case "gt" -> a > b ? 1 : 0;
                    case "ge" -> a >= b ? 1 : 0;
                    case "and" -> (a != 0 && b != 0) ? 1 : 0;
                    case "or" -> (a != 0 || b != 0) ? 1 : 0;
                    default -> throw new IllegalStateException(p);
                };
                st.add(res);
            }
            case "eq", "ne" -> {
                int sz = popInt(st);
                List<Integer> b = popN(st, sz);
                List<Integer> a = popN(st, sz);
                boolean equal = a.equals(b);
                st.add(equal == "eq".equals(p) ? 1 : 0);
            }
            case "neg" -> st.add(-popInt(st));
            case "not" -> st.add(popInt(st) == 0 ? 1 : 0);
            case "succ" -> st.add(popInt(st) + 1);
            case "pred" -> st.add(popInt(st) - 1);
            case "id" -> { /* no-op */ }
            case "putint" -> out.append(popInt(st));
            case "puteol" -> out.append('\n');
            case "getint" -> {
                int addr = popInt(st);
                int value = scanner.nextInt();
                storeSlice(st, addr, List.of(value));
            }
            default -> throw new IllegalArgumentException("Primitiva desconhecida: " + p);
        }
    }

    private int requireInt(String raw, String field, Instruction ins) {
        if (raw == null) {
            throw new IllegalArgumentException(
                    "Campo '" + field + "' ausente na instrucao: " + ins.op()
            );
        }
        return Integer.parseInt(raw);
    }

    private int popInt(List<Integer> st) {
        if (st.isEmpty()) {
            throw new IllegalStateException("Stack underflow: pilha vazia");
        }
        Integer value = st.remove(st.size() - 1);
        if (value == null) {
            throw new IllegalStateException("Tentativa de ler valor nao inicializado (null) da pilha");
        }
        return value;
    }

    private List<Integer> popN(List<Integer> st, int k) {
        if (k < 0) {
            throw new IllegalArgumentException("Quantidade negativa ao desempilhar: " + k);
        }
        if (k == 0) return List.of();
        if (st.size() < k) {
            throw new IllegalStateException("Stack underflow ao remover " + k + " elemento(s)");
        }
        int from = st.size() - k;
        List<Integer> slice = new ArrayList<>(st.subList(from, st.size()));
        st.subList(from, st.size()).clear();
        return slice;
    }

    private List<Integer> loadSlice(List<Integer> st, int addr, int k) {
        if (k < 0 || addr < 0 || addr + k > st.size()) {
            throw new IllegalStateException(
                    "Leitura fora dos limites da pilha: addr=" + addr + ", k=" + k + ", tamanho=" + st.size()
            );
        }
        return new ArrayList<>(st.subList(addr, addr + k));
    }

    private void storeSlice(List<Integer> st, int addr, List<Integer> values) {
        if (values.isEmpty()) return;
        if (addr < 0) {
            throw new IllegalStateException("Endereco de escrita negativo: " + addr);
        }
        while (st.size() < addr + values.size()) {
            st.add(null);
        }
        for (int i = 0; i < values.size(); i++) {
            st.set(addr + i, values.get(i));
        }
    }
}