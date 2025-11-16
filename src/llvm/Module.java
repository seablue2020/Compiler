package llvm;

import llvm.value.Function;
import llvm.value.GlobalValue;

import java.util.ArrayList;
import java.util.List;

public class Module extends Value {

    // 全局变量列表
    public final List<GlobalValue> globalVariables = new ArrayList<>();

    // 函数列表
    public final List<Function> functions = new ArrayList<>();

}
