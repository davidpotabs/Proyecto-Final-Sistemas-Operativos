import java.util.ArrayList;
import java.util.List;

public class MemoryManager {
    private final int total;
    private final List<MemBlock> blocks = new ArrayList<>();

    public MemoryManager(int total) {
        this.total = total;
        blocks.add(new MemBlock(0, total, true, -1));
    }
//Busca entre los bloques T
    public synchronized boolean allocateForTask(Task t) {
        int need = t.memoryRequired;
        for (int i = 0; i < blocks.size(); i++) {
            MemBlock b = blocks.get(i);
            if (b.free && b.size >= need) {
                if (b.size == need) {
                    b.free = false;
                    b.taskId = t.id;
                } else {
//Div
                    MemBlock used = new MemBlock(b.start, need, false, t.id);
                    MemBlock remain = new MemBlock(b.start + need, b.size - need, true, -1);
                    blocks.set(i, used);
                    blocks.add(i + 1, remain);
                }
                return true;
            }
        }
        return false;
    }

//Bs Asignacion Libre
    public synchronized void freeTaskMemory(Task t) {
        for (int i = 0; i < blocks.size(); i++) {
            MemBlock b = blocks.get(i);
            if (!b.free && b.taskId == t.id) {
                b.free = true;
                b.taskId = -1;
            }
        }
//Comp
        for (int i = 0; i < blocks.size() - 1; ) {
            MemBlock a = blocks.get(i);
            MemBlock b = blocks.get(i + 1);
            if (a.free && b.free) {
                a.size += b.size;
                blocks.remove(i + 1);
            } else {
                i++;
            }
        }
    }
//Snp copy
    public synchronized List<MemBlock> getSnapshot() {
        List<MemBlock> copy = new ArrayList<>();
        for (MemBlock b : blocks) {
            copy.add(new MemBlock(b.start, b.size, b.free, b.taskId));
        }
        return copy;
    }
    public int getTotal() {
        return total;
    }

//Reset   
    public synchronized void reset() {
        blocks.clear();
        blocks.add(new MemBlock(0, total, true, -1));
    }

    public static class MemBlock {
    public final int start;
    public int size;
    public boolean free;
    public int taskId;

public MemBlock(int start, int size, boolean free, int taskId) {
    this.start = start;
    this.size = size;
    this.free = free;
    this.taskId = taskId;
        } 
    }
}