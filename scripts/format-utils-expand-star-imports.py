#!/usr/bin/env python
# -*- coding: utf-8 -*-
import io, os, re, sys

ROOT = sys.argv[1] if len(sys.argv) > 1 else os.path.join('scene-server', 'src')

CANDIDATES = {
    'java.util': """ArrayList Arrays BitSet Calendar Collection Collections Comparator Currency Date Deque EnumMap
        EnumSet Formatter HashMap HashSet Hashtable IdentityHashMap Iterator LinkedHashMap LinkedHashSet LinkedList List
        ListIterator Locale Map NavigableMap NavigableSet Objects Optional OptionalDouble OptionalInt OptionalLong
        PriorityQueue Properties Queue Random Set SortedMap SortedSet Spliterator StringJoiner StringTokenizer
        Timer TimerTask TreeMap TreeSet UUID Vector""".split(),
    'java.util.concurrent': """ArrayBlockingQueue BlockingQueue Callable CompletionException CompletionService CompletableFuture ConcurrentHashMap
        ConcurrentLinkedDeque ConcurrentLinkedQueue ConcurrentMap ConcurrentSkipListMap CopyOnWriteArrayList
        CountDownLatch CyclicBarrier ExecutionException ExecutorService Executors ForkJoinPool Future
        LinkedBlockingQueue Phaser RejectedExecutionHandler ScheduledExecutorService Semaphore
        ScheduledFuture ScheduledThreadPoolExecutor SynchronousQueue ThreadFactory ThreadLocalRandom ThreadPoolExecutor TimeUnit TimeoutException
        atomic.AtomicBoolean atomic.AtomicInteger atomic.AtomicLong atomic.AtomicReference
        locks.Lock locks.ReentrantLock locks.ReentrantReadWriteLock""".split(),
    'org.junit.jupiter.api': """AfterAll AfterEach BeforeAll BeforeEach Disabled DisplayName Nested Order
        ParameterizedTest RepeatedTest Tag Test TestInstance TestMethodOrder TestTemplate Timeout
        MethodOrderer""".split(),
    'org.junit.jupiter.params.provider': """Arguments ArgumentsSource CsvSource EnumSource MethodSource
        NullAndEmptySource NullSource ValueSource""".split(),
    'org.mockito': """AdditionalAnswers Answer ArgumentCaptor ArgumentMatchers InOrder InjectMocks InvocationOnMock
        Mock MockitoAnnotations MockitoSession Spy Captor""".split(),
    'org.mockito.junit.jupiter': """MockitoExtension MockitoSettings""".split(),
    'io.netty.channel': '''Channel ChannelDuplexHandler ChannelFuture ChannelFutureListener ChannelHandler ChannelHandlerContext ChannelId ChannelInboundHandler ChannelInboundHandlerAdapter ChannelInitializer ChannelOption ChannelOutboundHandler ChannelPipeline ChannelPromise EventLoopGroup SimpleChannelInboundHandler ChannelInboundInvoker DefaultChannelPipeline'''.split(),
    'jakarta.persistence': '''Basic Column Embeddable Embedded Entity EntityManager EnumType Enumerated FetchType GeneratedValue GenerationType Id Index JoinColumn Lob ManyToMany ManyToOne MappedSuperclass OneToMany OneToOne PersistenceContext PostLoad PostPersist PostRemove PostUpdate PrePersist PreRemove PreUpdate Query SequenceGenerator Table Temporal TemporalType Transient TypedQuery UniqueConstraint Version'''.split(),
    'org.openjdk.jmh.annotations': """AuxCounters Benchmark BenchmarkMode CompilerControl Fork Group GroupThreads
        Level Measurement Mode OutputTimeUnit Param Scope Setup State TearDown Threads Timeout Warmup""".split(),
}

STATIC_CANDIDATES = {
    'org.junit.jupiter.api.Assertions': """assertAll assertArrayEquals assertDoesNotThrow assertEquals assertFalse
        assertInstanceOf assertIterableEquals assertLinesMatch assertNotEquals assertNotNull assertNotSame
        assertNull assertSame assertThrows assertTimeout assertTimeoutPreemptively assertTrue fail""".split(),
    'org.mockito.Mockito': """after any anyBoolean anyByte anyChar anyCollection anyDouble anyFloat anyInt anyIterable
        anyList anyLong anyMap anyObject anySet anyShort anyString argThat atLeast atLeastOnce atMost clearInvocations
        description doAnswer doCallRealMethod doNothing doReturn doThrow eq ignoreStubs inOrder isA isNotNull isNull
        lenient mock mockConstruction mockStatic never nullable only reset same spy timeout times verify
        verifyNoInteractions verifyNoMoreInteractions when withSettings""".split(),
    'org.mockito.ArgumentMatchers': """any anyBoolean anyInt anyLong anyString anyList anyMap anySet eq isA isNull
        isNotNull nullable argThat""".split(),
    'org.assertj.core.api.Assertions': """assertThat assertThatCode assertThatExceptionOfType assertThatNoException
        assertThatNullPointerException assertThatThrownBy catchThrowable catchThrowableOfType entry fail
        failBecauseExceptionWasNotThrown offset tuple within""".split(),
}

STAR_RE = re.compile(r'^import\s+(static\s+)?([\w.]+)\*\s*;')


def package_classes(pkg):
    rel = os.path.join(*pkg.split('.'))
    for base in (os.path.join(ROOT, 'main', 'java'), os.path.join(ROOT, 'test', 'java')):
        d = os.path.join(base, rel)
        if os.path.isdir(d):
            return sorted(fn[:-5] for fn in os.listdir(d) if fn.endswith('.java'))
    return None


def expand(is_static, pkg):
    if is_static:
        names = STATIC_CANDIDATES.get(pkg)
    else:
        names = CANDIDATES.get(pkg)
        if names is None:
            names = package_classes(pkg)
    if not names:
        sys.stderr.write('WARN: no candidates for %s\n' % pkg)
        return None
    prefix = 'import static ' if is_static else 'import '
    return ['%s%s.%s;' % (prefix, pkg, n) for n in names]


def process(path):
    with io.open(path, encoding='utf-8', newline='') as f:
        text = f.read()
    crlf = '\r\n' in text
    lines = text.replace('\r\n', '\n').split('\n')
    out, changed = [], False
    for line in lines:
        m = STAR_RE.match(line)
        if m:
            new_lines = expand(bool(m.group(1)), m.group(2).rstrip('.'))
            if new_lines:
                out.extend(new_lines)
                changed = True
                continue
        out.append(line)
    if not changed:
        return False
    new_text = '\n'.join(out)
    if crlf:
        new_text = new_text.replace('\n', '\r\n')
    with io.open(path, 'w', encoding='utf-8', newline='') as f:
        f.write(new_text)
    return True


count = 0
for dirpath, _, files in os.walk(ROOT):
    for fn in files:
        if fn.endswith('.java') and process(os.path.join(dirpath, fn)):
            count += 1
print('expanded files: %d' % count)
