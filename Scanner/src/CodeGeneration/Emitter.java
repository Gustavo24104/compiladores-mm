package CodeGeneration;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

public class Emitter {
    static class Instruction {
        String op, n, reg, d;
    }

    static final Set<String> TEM_N = Set.of("LOAD", "lOADI", "STORE", "STOREI", "POP", "JUMPIF", "RETURN");
    final List<Instruction> codigo = new ArrayList<>();
    final List<Label> labels = new ArrayList<>();

    public int emit(String op, int n, String reg, int d) {
        Instruction i = new Instruction();
        i.reg = reg;
        i.op = op;
        i.n = TEM_N.contains(op) ? "" + n : null;
        i.d = op.equals("HALT") ? null : "" + d;
        codigo.add(i);
        return codigo.size() - 1;
    }

    public String getUltima() {
        return codigo.getLast().op;
    }

    public void prim(String name) {
        codigo.get(emit("CALL", 0, "PB", 0)).d = name;
    }

    public void emitJump(String op, int n, Label alvo) {
        int a = emit(op, n, "CB", alvo.address);
        if(alvo.address < 0) alvo.pending.add(a);
    }

    public Label newLabel() {
        Label l = new Label();
        labels.add(l);
        return l;
    }

    public void place(Label l) {
        l.address = codigo.size();
        for (int a : l.pending){
            codigo.get(a).d = "" + l.address;
        }
        l.pending.clear();
    }

    public void emitCall(String regSL, Label alvo) {
        emitJump("CALL", 0, alvo);
        codigo.getLast().n = regSL;
    }

    public String listing() {
        for (Label l : labels) {
            if(!l.pending.isEmpty()) throw new IllegalStateException("Sem place()");
        }
        return dump();
    }

    String dump() {
        StringBuilder sb = new StringBuilder();
        for(int a  = 0; a < codigo.size(); ++a) {
            Instruction i = codigo.get(a);
            String t = i.op + (i.n == null ? "" : "(" + i.n + ")");
            if (i.d != null) t += " " + i.d + (i.reg == null ? "" : "[" + i.reg + "]" );
            sb.append(String.format("%-18s ; %d%n", t, a));
        }
        return sb.toString();
    }

}
