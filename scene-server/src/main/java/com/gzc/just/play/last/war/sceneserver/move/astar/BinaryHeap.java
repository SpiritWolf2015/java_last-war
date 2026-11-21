package com.gzc.just.play.last.war.sceneserver.move.astar;

/** BinaryHeap（自 AStarPathFinder 拆分出的顶层类型）。 */
public class BinaryHeap {
    final Node[] heap;

    int size = 0;

    BinaryHeap(int capacity) {
        int cap = Math.max(8, capacity);
        this.heap = new Node[cap];
    }

    boolean isEmpty() {
        return size <= 0;
    }

    void push(Node n) {
        if (size >= heap.length) {
            // 对齐 C++ 的“open 表有上限”：超出直接丢弃（等价于本次搜索更可能失败）。
            return;
        }
        heap[size] = n;
        n.heapIndex = size;
        siftUp(size);
        size++;
    }

    Node popMin() {
        Node min = heap[0];
        size--;
        if (size > 0) {
            Node last = heap[size];
            heap[0] = last;
            last.heapIndex = 0;
            heap[size] = null;
            siftDown(0);
        } else {
            heap[0] = null;
        }
        min.heapIndex = -1;
        return min;
    }

    void decreaseKey(Node n) {
        int idx = n.heapIndex;
        if (idx >= 0) {
            siftUp(idx);
        }
    }

    void siftUp(int idx) {
        while (idx > 0) {
            int p = (idx - 1) >>> 1;
            if (less(heap[idx], heap[p])) {
                swap(idx, p);
                idx = p;
            } else {
                break;
            }
        }
    }

    void siftDown(int idx) {
        while (true) {
            int l = (idx << 1) + 1;
            if (l >= size) {
                break;
            }
            int r = l + 1;
            int m = (r < size && less(heap[r], heap[l])) ? r : l;
            if (less(heap[m], heap[idx])) {
                swap(m, idx);
                idx = m;
            } else {
                break;
            }
        }
    }

    void swap(int a, int b) {
        Node na = heap[a];
        Node nb = heap[b];
        heap[a] = nb;
        heap[b] = na;
        nb.heapIndex = a;
        na.heapIndex = b;
    }

    boolean less(Node a, Node b) {
        if (a.f != b.f) {
            return a.f < b.f;
        }
        // tie-break：h 更小优先（更接近目标）
        return a.h < b.h;
    }
}
