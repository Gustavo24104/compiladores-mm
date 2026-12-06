package CodeGeneration;

import java.util.ArrayList;
import java.util.List;

public class Label {
    int address = -1;

    final List<Integer> pending = new ArrayList<>();
    public int getAddress() {
        return address;
    }
    public void setAddress(int address) {
        this.address = address;
    }
}

