package visitor;

import CodeGeneration.Emitter;
import ast.*;
import symboltable.StackSymbolTable;
import symboltable.SymbolTable;

public class CodeGenVisitor implements Visitor<Void> {

    final Emitter e = new Emitter();
    final SymbolTable table = new StackSymbolTable();
    int level = 0;
    int next = 0;

    String listing(No programa) {
        programa.accept(this);
        e.emit("HALT", 0, null, 0);
        return e.listing();
    }


    @Override
    public Void visitBinExp(BinExp node) {
        return null;
    }

    @Override
    public Void visitUnaryExp(UnaryExp node) {
        return null;
    }

    @Override
    public Void visitConstExp(ConstExp node) {
        return null;
    }

    @Override
    public Void visitAtribExp(AtribExp node) {
        return null;
    }

    @Override
    public Void visitChamadaExp(ChamadaExp node) {
        return null;
    }

    @Override
    public Void visitDeclVarGlobal(DeclVarGlobal node) {
        return null;
    }

    @Override
    public Void visitDeclVarLocal(DeclVarLocal node) {
        return null;
    }

    @Override
    public Void visitDeclFunc(DeclFunc node) {
        return null;
    }

    @Override
    public Void visitIfDecl(IfDecl node) {
        return null;
    }

    @Override
    public Void visitElseDecl(ElseDecl node) {
        return null;
    }

    @Override
    public Void visitWhileDecl(WhileDecl node) {
        return null;
    }

    @Override
    public Void visitForDecl(ForDecl node) {
        return null;
    }

    @Override
    public Void visitBlocoDecl(BlocoDecl node) {
        return null;
    }

    @Override
    public Void visitReturnDecl(ReturnDecl node) {
        return null;
    }

    @Override
    public Void visitComandoExp(ComandoExp node) {
        return null;
    }

    @Override
    public Void visitTipo(Tipo node) {
        return null;
    }

    @Override
    public Void visitNoIdentificador(NoIdentificador node) {
        return null;
    }

    @Override
    public Void visitParamNo(ParamNo node) {
        return null;
    }

    @Override
    public Void visitNoInicial(NoInicial node) {
        return null;
    }
}
