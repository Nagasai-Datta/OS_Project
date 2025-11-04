import java.util.*;
import java.util.stream.Collectors;

/**
 * ---------------------------------------------------------------
 * COMPONENT 1: The Task Data Class (Task.java)
 * ---------------------------------------------------------------
 * Holds all properties and state for a single task.
 */
class Task {
    String id;
    int arrivalTime;
    int burstTime; // The original execution time
    int priority;
    int period; // For RMS/EDF
    int deadline; // Relative deadline, for RMS/EDF

    // --- Simulation state variables ---
    int remainingBurstTime;
    int nextReadyTime; // For periodic tasks
    int absoluteDeadline; // For EDF/RMS
    int waitTime;
    int completionTime;

    // Constructor for Aperiodic Tasks (Priority, RR)
    public Task(String id, int arrivalTime, int burstTime, int priority) {
        this.id = id;
        this.arrivalTime = arrivalTime;
        this.burstTime = burstTime;
        this.priority = priority;
        this.remainingBurstTime = burstTime;
        this.waitTime = 0;
        this.period = 0;
        this.deadline = 0;
    }

    // Constructor for Periodic Tasks (RMS, EDF)
    public Task(String id, int arrivalTime, int burstTime, int period, int deadline) {
        this.id = id;
        this.arrivalTime = arrivalTime;
        this.burstTime = burstTime;
        this.period = period;
        this.deadline = deadline;
        this.priority = 0; // Not used by RMS/EDF

        // Initial state
        this.remainingBurstTime = burstTime;
        this.nextReadyTime = arrivalTime;
        this.absoluteDeadline = arrivalTime + deadline;
        this.waitTime = 0;
    }

    // Copy constructor to create new instances (e.g., for periodic tasks)
    public Task(Task other) {
        this.id = other.id;
        this.arrivalTime = other.arrivalTime;
        this.burstTime = other.burstTime;
        this.priority = other.priority;
        this.period = other.period;
        this.deadline = other.deadline;

        this.remainingBurstTime = other.burstTime;
        this.nextReadyTime = other.nextReadyTime;
        this.absoluteDeadline = other.absoluteDeadline;
        this.waitTime = 0;
    }

    // Special copy for a new periodic instance
    public Task newPeriodicInstance(int currentTime) {
        Task t = new Task(this);
        t.arrivalTime = currentTime; // The arrival time of this *instance*
        t.remainingBurstTime = t.burstTime;
        t.nextReadyTime = currentTime + t.period;
        t.absoluteDeadline = currentTime + t.deadline;
        t.waitTime = 0;
        return t;
    }

    @Override
    public String toString() {
        return "Task[" + id + "]";
    }
}

/**
 * ---------------------------------------------------------------
 * COMPONENT 2: The SimulationResult Class (SimulationResult.java)
 * ---------------------------------------------------------------
 * Holds the final metrics from a simulation run.
 */
class SimulationResult {
    String algorithmName;
    String scenarioName;
    int totalTasksCompleted;
    int cpuIdleTime;
    int totalContextSwitches;
    int totalDeadlineMisses;
    double totalWaitTime;
    double totalTurnaroundTime;

    public SimulationResult(String algorithmName, String scenarioName) {
        this.algorithmName = algorithmName;
        this.scenarioName = scenarioName;
    }

    public double getAverageWaitTime() {
        return (totalTasksCompleted == 0) ? 0 : totalWaitTime / totalTasksCompleted;
    }

    public double getAverageTurnaroundTime() {
        return (totalTasksCompleted == 0) ? 0 : totalTurnaroundTime / totalTasksCompleted;
    }
}

/**
 * ---------------------------------------------------------------
 * COMPONENT 3: The Scheduler Interface (IScheduler.java)
 * ---------------------------------------------------------------
 * Defines the contract for all schedulers.
 */
interface IScheduler {
    /**
     * Runs a simulation of the scheduling algorithm.
     * 
     * @param tasks          The list of tasks to be scheduled.
     * @param simulationTime The total time to run the simulation.
     */
    SimulationResult runSimulation(List<Task> tasks, int simulationTime);
}

/**
 * ---------------------------------------------------------------
 * COMPONENT 4a: PriorityScheduler.java (Preemptive)
 * ---------------------------------------------------------------
 */
class PriorityScheduler implements IScheduler {
    @Override
    public SimulationResult runSimulation(List<Task> tasks, int simulationTime) {
        System.out.println("--- Running Preemptive Priority Scheduling ---");

        // Lower number = higher priority
        PriorityQueue<Task> readyQueue = new PriorityQueue<>(Comparator.comparingInt(t -> t.priority));

        // Create deep copies of the task list to not mutate the original
        List<Task> taskList = tasks.stream().map(Task::new).collect(Collectors.toList());
        SimulationResult result = new SimulationResult("Priority", "Aperiodic");

        int currentTime = 0;
        Task runningTask = null;
        Task previousTask = null;

        List<Task> tasksToArrive = new ArrayList<>(taskList);
        List<Task> completedTasks = new ArrayList<>();

        System.out.println("Time | Task Running | Ready Queue (Task[Priority])");
        System.out.println("-----|--------------|------------------------------");

        // Run until all tasks are completed, even if it exceeds simulationTime
        while (completedTasks.size() < taskList.size()) {

            // 1. Add new tasks that have arrived
            Iterator<Task> iterator = tasksToArrive.iterator();
            while (iterator.hasNext()) {
                Task t = iterator.next();
                if (t.arrivalTime == currentTime) {
                    readyQueue.add(t);
                    System.out.println("     | Task " + t.id + " (P" + t.priority + ") arrived.");
                    iterator.remove();
                }
            }

            // 2. Check if the running task should be preempted
            if (runningTask != null && !readyQueue.isEmpty() && readyQueue.peek().priority < runningTask.priority) {
                System.out.println("     | PREEMPTION: " + readyQueue.peek().id + " (P" + readyQueue.peek().priority +
                        ") preempts " + runningTask.id + " (P" + runningTask.priority + ")");
                readyQueue.add(runningTask);
                runningTask = null;
            }

            // 3. If CPU is idle, get the highest priority task
            if (runningTask == null && !readyQueue.isEmpty()) {
                runningTask = readyQueue.poll();
            }

            // 4. Update metrics based on context switch
            // A switch from null to a task is also a context switch.
            if (runningTask != previousTask) {
                result.totalContextSwitches++;
                previousTask = runningTask;
            }

            // 5. Simulate one time unit
            String queueStr = readyQueue.stream().map(t -> t.id + "[" + t.priority + "]")
                    .collect(Collectors.joining(", "));
            if (runningTask != null) {
                System.out.printf("%-5d| %-12s | %s%n", currentTime, "Running: " + runningTask.id, queueStr);
                runningTask.remainingBurstTime--;

                // 6. Handle task completion
                if (runningTask.remainingBurstTime == 0) {
                    System.out.println(
                            "     | *** Task " + runningTask.id + " completed at " + (currentTime + 1) + " ***");
                    runningTask.completionTime = currentTime + 1;
                    int turnaround = runningTask.completionTime - runningTask.arrivalTime;
                    runningTask.waitTime = turnaround - runningTask.burstTime;

                    result.totalTurnaroundTime += turnaround;
                    result.totalWaitTime += runningTask.waitTime;

                    completedTasks.add(runningTask);
                    runningTask = null;
                }
            } else {
                System.out.printf("%-5d| %-12s | %s%n", currentTime, "Idle", queueStr);
                result.cpuIdleTime++;
            }

            // 7. Update wait time for all tasks in the ready queue
            for (Task t : readyQueue) {
                t.waitTime++;
            }

            currentTime++;
        }

        // Final metrics
        result.totalTasksCompleted = completedTasks.size();
        System.out.println("--- Priority Scheduling Complete ---");
        System.out.printf("     Summary: Ctx Switches: %d, CPU Idle: %d, Avg Wait: %.2f%n%n",
                result.totalContextSwitches, result.cpuIdleTime, result.getAverageWaitTime());
        return result;
    }
}

/**
 * ---------------------------------------------------------------
 * COMPONENT 4b: RoundRobinScheduler.java
 * ---------------------------------------------------------------
 */
class RoundRobinScheduler implements IScheduler {
    private int timeQuantum = 3; // Set time quantum

    @Override
    public SimulationResult runSimulation(List<Task> tasks, int simulationTime) {
        System.out.println("--- Running Round Robin Scheduling (Quantum=" + timeQuantum + ") ---");

        Queue<Task> readyQueue = new LinkedList<>();
        List<Task> taskList = tasks.stream().map(Task::new).collect(Collectors.toList());
        SimulationResult result = new SimulationResult("Round Robin", "Aperiodic");

        int currentTime = 0;
        Task runningTask = null;
        Task previousTask = null;
        int quantumClock = 0;

        List<Task> tasksToArrive = new ArrayList<>(taskList);
        List<Task> completedTasks = new ArrayList<>();

        System.out.println("Time | Task Running | Ready Queue");
        System.out.println("-----|--------------|------------------------------");

        while (completedTasks.size() < taskList.size()) {

            // 1. Add new tasks that have arrived
            Iterator<Task> iterator = tasksToArrive.iterator();
            while (iterator.hasNext()) {
                Task t = iterator.next();
                if (t.arrivalTime == currentTime) {
                    readyQueue.add(t);
                    System.out.println("     | Task " + t.id + " arrived.");
                    iterator.remove();
                }
            }

            // 2. If CPU is idle, get next task
            if (runningTask == null && !readyQueue.isEmpty()) {
                runningTask = readyQueue.poll();
                quantumClock = 0; // Reset quantum
            }

            // 3. Update context switch metric
            if (runningTask != previousTask) {
                result.totalContextSwitches++;
                previousTask = runningTask;
            }

            // 4. Simulate one time unit
            String queueStr = readyQueue.stream().map(t -> t.id).collect(Collectors.joining(", "));
            if (runningTask != null) {
                System.out.printf("%-5d| %-12s | %s%n", currentTime, "Running: " + runningTask.id, queueStr);
                runningTask.remainingBurstTime--;
                quantumClock++;

                // 5. Handle task completion
                if (runningTask.remainingBurstTime == 0) {
                    System.out.println(
                            "     | *** Task " + runningTask.id + " completed at " + (currentTime + 1) + " ***");
                    runningTask.completionTime = currentTime + 1;
                    int turnaround = runningTask.completionTime - runningTask.arrivalTime;
                    runningTask.waitTime = turnaround - runningTask.burstTime;

                    result.totalTurnaroundTime += turnaround;
                    result.totalWaitTime += runningTask.waitTime;

                    completedTasks.add(runningTask);
                    runningTask = null;
                }
                // 6. Handle quantum expiry
                else if (quantumClock == timeQuantum) {
                    System.out.println("     | QUANTUM EXPIRED. Task " + runningTask.id + " moved to back of queue.");
                    readyQueue.add(runningTask); // Add back to queue
                    runningTask = null;
                }

            } else {
                System.out.printf("%-5d| %-12s | %s%n", currentTime, "Idle", queueStr);
                result.cpuIdleTime++;
            }

            // 7. Update wait time for all tasks in the ready queue
            for (Task t : readyQueue) {
                t.waitTime++;
            }

            currentTime++;
        }

        // Final metrics
        result.totalTasksCompleted = completedTasks.size();
        System.out.println("--- Round Robin Scheduling Complete ---");
        System.out.printf("     Summary: Ctx Switches: %d, CPU Idle: %d, Avg Wait: %.2f%n%n",
                result.totalContextSwitches, result.cpuIdleTime, result.getAverageWaitTime());
        return result;
    }
}

/**
 * ---------------------------------------------------------------
 * COMPONENT 4c: RMSScheduler.java (Rate Monotonic)
 * ---------------------------------------------------------------
 */
class RMSScheduler implements IScheduler {

    // Comparator for RMS: Shortest Period = Highest Priority
    private Comparator<Task> rmsComparator = Comparator.comparingInt(t -> t.period);

    @Override
    public SimulationResult runSimulation(List<Task> tasks, int simulationTime) {
        System.out.println("--- Running Rate Monotonic Scheduling (RMS) ---");

        PriorityQueue<Task> readyQueue = new PriorityQueue<>(rmsComparator);
        List<Task> periodicTaskTemplates = tasks.stream().map(Task::new).collect(Collectors.toList());
        SimulationResult result = new SimulationResult("RMS", "Periodic");

        int currentTime = 0;
        Task runningTask = null;
        Task previousTask = null;

        List<Task> completedInstances = new ArrayList<>();

        System.out.println("Time | Task Running | Ready Queue (Task[Period])");
        System.out.println("-----|--------------|------------------------------");

        while (currentTime < simulationTime) {

            // 1. Add new periodic instances that have arrived
            for (Task t : periodicTaskTemplates) {
                if (currentTime == t.nextReadyTime) {
                    System.out.println("     | Task " + t.id + " (P:" + t.period + ", D:" + (currentTime + t.deadline)
                            + ") arrived.");
                    readyQueue.add(t.newPeriodicInstance(currentTime));
                    t.nextReadyTime += t.period; // Set next arrival for the template
                }
            }

            // 2. Check for preemption
            if (runningTask != null && !readyQueue.isEmpty()
                    && rmsComparator.compare(readyQueue.peek(), runningTask) < 0) {
                System.out.println("     | PREEMPTION: " + readyQueue.peek().id + " (P" + readyQueue.peek().period +
                        ") preempts " + runningTask.id + " (P" + runningTask.period + ")");
                readyQueue.add(runningTask);
                runningTask = null;
            }

            // 3. If CPU is idle, get highest priority (shortest period) task
            if (runningTask == null && !readyQueue.isEmpty()) {
                runningTask = readyQueue.poll();
            }

            // 4. Update context switch metric
            if (runningTask != previousTask) {
                result.totalContextSwitches++;
                previousTask = runningTask;
            }

            // 5. Simulate one time unit
            String queueStr = readyQueue.stream().map(t -> t.id + "[" + t.period + "]")
                    .collect(Collectors.joining(", "));
            if (runningTask != null) {
                System.out.printf("%-5d| %-12s | %s%n", currentTime, "Running: " + runningTask.id, queueStr);
                runningTask.remainingBurstTime--;

                // 6. Handle task instance completion
                if (runningTask.remainingBurstTime == 0) {
                    runningTask.completionTime = currentTime + 1;
                    int turnaround = runningTask.completionTime - runningTask.arrivalTime;
                    runningTask.waitTime = turnaround - runningTask.burstTime;

                    result.totalTurnaroundTime += turnaround;
                    result.totalWaitTime += runningTask.waitTime;
                    completedInstances.add(runningTask);

                    // *** CORRECTED DEADLINE CHECK ***
                    if (runningTask.completionTime > runningTask.absoluteDeadline) {
                        result.totalDeadlineMisses++;
                        System.out.println("     | !!! DEADLINE MISS: " + runningTask.id + " completed at "
                                + runningTask.completionTime +
                                " (Deadline was " + runningTask.absoluteDeadline + ")");
                    } else {
                        System.out.println("     | *** Task " + runningTask.id + " instance completed at "
                                + runningTask.completionTime + " ***");
                    }
                    runningTask = null;
                }
            } else {
                System.out.printf("%-5d| %-12s | %s%n", currentTime, "Idle", queueStr);
                result.cpuIdleTime++;
            }

            // 7. Update wait time for all tasks in the ready queue
            for (Task t : readyQueue) {
                t.waitTime++;
            }

            // 8. Check for deadline misses for tasks still in queue or running
            // This is a more robust check for any task that hits its deadline
            Iterator<Task> itr = readyQueue.iterator();
            while (itr.hasNext()) {
                Task t = itr.next();
                if (t.absoluteDeadline == currentTime) {
                    result.totalDeadlineMisses++;
                    System.out.println(
                            "     | !!! DEADLINE MISS: " + t.id + " (in queue) missed deadline " + t.absoluteDeadline);
                    itr.remove(); // Remove task that missed deadline
                }
            }
            if (runningTask != null && runningTask.absoluteDeadline == currentTime) {
                result.totalDeadlineMisses++;
                System.out.println("     | !!! DEADLINE MISS: " + runningTask.id + " (running) missed deadline "
                        + runningTask.absoluteDeadline);
                runningTask = null; // Task fails
            }

            currentTime++;
        }

        // Final metrics
        result.totalTasksCompleted = completedInstances.size();
        System.out.println("--- RMS Simulation Complete ---");
        System.out.printf("     Summary: Ctx Switches: %d, CPU Idle: %d, Avg Wait: %.2f, Deadlines Missed: %d%n%n",
                result.totalContextSwitches, result.cpuIdleTime, result.getAverageWaitTime(),
                result.totalDeadlineMisses);
        return result;
    }
}

/**
 * ---------------------------------------------------------------
 * COMPONENT 4d: EDFScheduler.java (Earliest Deadline First)
 * ---------------------------------------------------------------
 */
class EDFScheduler implements IScheduler {

    // Comparator for EDF: Earliest Absolute Deadline = Highest Priority
    private Comparator<Task> edfComparator = Comparator.comparingInt(t -> t.absoluteDeadline);

    @Override
    public SimulationResult runSimulation(List<Task> tasks, int simulationTime) {
        System.out.println("--- Running Earliest Deadline First (EDF) Scheduling ---");

        PriorityQueue<Task> readyQueue = new PriorityQueue<>(edfComparator);
        List<Task> periodicTaskTemplates = tasks.stream().map(Task::new).collect(Collectors.toList());
        SimulationResult result = new SimulationResult("EDF", "Periodic");

        int currentTime = 0;
        Task runningTask = null;
        Task previousTask = null;

        List<Task> completedInstances = new ArrayList<>();

        System.out.println("Time | Task Running | Ready Queue (Task[Deadline])");
        System.out.println("-----|--------------|--------------------------------");

        while (currentTime < simulationTime) {

            // 1. Add tasks that become ready
            for (Task t : periodicTaskTemplates) {
                if (currentTime == t.nextReadyTime) {
                    System.out.println("     | Task " + t.id + " (P:" + t.period + ", D:" + (currentTime + t.deadline)
                            + ") arrived.");
                    readyQueue.add(t.newPeriodicInstance(currentTime));
                    t.nextReadyTime += t.period; // Set next arrival for the template
                }
            }

            // 2. Check for preemption
            if (runningTask != null && !readyQueue.isEmpty()
                    && edfComparator.compare(readyQueue.peek(), runningTask) < 0) {
                System.out.println(
                        "     | PREEMPTION: " + readyQueue.peek().id + " (D" + readyQueue.peek().absoluteDeadline +
                                ") preempts " + runningTask.id + " (D" + runningTask.absoluteDeadline + ")");
                readyQueue.add(runningTask);
                runningTask = null;
            }

            // 3. If CPU is idle, get highest priority (earliest deadline) task
            if (runningTask == null && !readyQueue.isEmpty()) {
                runningTask = readyQueue.poll();
            }

            // 4. Update context switch metric
            if (runningTask != previousTask) {
                result.totalContextSwitches++;
                previousTask = runningTask;
            }

            // 5. Simulate one time unit
            String queueStr = readyQueue.stream().map(t -> t.id + "[" + t.absoluteDeadline + "]")
                    .collect(Collectors.joining(", "));
            if (runningTask != null) {
                System.out.printf("%-5d| %-12s | %s%n", currentTime, "Running: " + runningTask.id, queueStr);
                runningTask.remainingBurstTime--;

                // 6. Handle task instance completion
                if (runningTask.remainingBurstTime == 0) {
                    runningTask.completionTime = currentTime + 1;
                    int turnaround = runningTask.completionTime - runningTask.arrivalTime;
                    runningTask.waitTime = turnaround - runningTask.burstTime;

                    result.totalTurnaroundTime += turnaround;
                    result.totalWaitTime += runningTask.waitTime;
                    completedInstances.add(runningTask);

                    // *** CORRECTED DEADLINE CHECK ***
                    if (runningTask.completionTime > runningTask.absoluteDeadline) {
                        result.totalDeadlineMisses++;
                        System.out.println("     | !!! DEADLINE MISS: " + runningTask.id + " completed at "
                                + runningTask.completionTime +
                                " (Deadline was " + runningTask.absoluteDeadline + ")");
                    } else {
                        System.out.println("     | *** Task " + runningTask.id + " instance completed at "
                                + runningTask.completionTime + " ***");
                    }
                    runningTask = null;
                }
            } else {
                System.out.printf("%-5d| %-12s | %s%n", currentTime, "Idle", queueStr);
                result.cpuIdleTime++;
            }

            // 7. Update wait time for all tasks in the ready queue
            for (Task t : readyQueue) {
                t.waitTime++;
            }

            // 8. Check for deadline misses for tasks still in queue or running
            Iterator<Task> itr = readyQueue.iterator();
            while (itr.hasNext()) {
                Task t = itr.next();
                if (t.absoluteDeadline == currentTime) {
                    result.totalDeadlineMisses++;
                    System.out.println(
                            "     | !!! DEADLINE MISS: " + t.id + " (in queue) missed deadline " + t.absoluteDeadline);
                    itr.remove(); // Remove task that missed deadline
                }
            }
            if (runningTask != null && runningTask.absoluteDeadline == currentTime) {
                result.totalDeadlineMisses++;
                System.out.println("     | !!! DEADLINE MISS: " + runningTask.id + " (running) missed deadline "
                        + runningTask.absoluteDeadline);
                runningTask = null; // Task fails
            }

            currentTime++;
        }

        // Final metrics
        result.totalTasksCompleted = completedInstances.size();
        System.out.println("--- EDF Simulation Complete ---");
        System.out.printf("     Summary: Ctx Switches: %d, CPU Idle: %d, Avg Wait: %.2f, Deadlines Missed: %d%n%n",
                result.totalContextSwitches, result.cpuIdleTime, result.getAverageWaitTime(),
                result.totalDeadlineMisses);
        return result;
    }
}

/**
 * ---------------------------------------------------------------
 * COMPONENT 5: The Main Simulator Class (Simulator.java)
 * ---------------------------------------------------------------
 * This class runs the entire simulation and prints the final
 * quantitative results table.
 */
public class Simulator {
    public static void main(String[] args) {

        List<SimulationResult> allResults = new ArrayList<>();

        // --- SCENARIO A: Aperiodic Task Set (for Priority and RR) ---
        // A complex scenario with 6 tasks, overlapping arrivals, and varied
        // priorities/bursts
        // to test preemption and starvation.
        List<Task> aperiodicTasks = new ArrayList<>();
        aperiodicTasks.add(new Task("T1", 0, 8, 2)); // P-Medium
        aperiodicTasks.add(new Task("T2", 1, 4, 1)); // P-High
        aperiodicTasks.add(new Task("T3", 2, 2, 3)); // P-Low
        aperiodicTasks.add(new Task("T4", 3, 5, 2)); // P-Medium
        aperiodicTasks.add(new Task("T5", 4, 3, 1)); // P-High
        aperiodicTasks.add(new Task("T6", 5, 4, 4)); // P-Lowest (Will be starved)

        // Run Scenario A
        IScheduler priority = new PriorityScheduler();
        allResults.add(priority.runSimulation(aperiodicTasks, 100));

        IScheduler roundRobin = new RoundRobinScheduler();
        allResults.add(roundRobin.runSimulation(aperiodicTasks, 100));

        // --- SCENARIO B: Periodic Task Set (for RMS and EDF) ---
        // A high-utilization, overloaded scenario (U > 1.0) to test failure modes.
        // U = (3/7) + (2/5) + (3/10) = 0.428 + 0.4 + 0.3 = 1.128 (112.8%)
        // This set is THEORETICALLY UNSCHEDULABLE by any algorithm.
        List<Task> periodicTasks = new ArrayList<>();
        periodicTasks.add(new Task("A", 0, 3, 7, 7)); // P-Medium (RMS), D-7
        periodicTasks.add(new Task("B", 0, 2, 5, 5)); // P-High (RMS), D-5
        periodicTasks.add(new Task("C", 0, 3, 10, 10)); // P-Low (RMS), D-10

        int simulationTime = 35; // Run for 35 time units (LCM of 5, 7, 10)

        // Run Scenario B
        IScheduler rms = new RMSScheduler();
        allResults.add(rms.runSimulation(periodicTasks, simulationTime));

        IScheduler edf = new EDFScheduler();
        allResults.add(edf.runSimulation(periodicTasks, simulationTime));

        // --- FINAL RESULTS TABLE ---
        printResultsTable(allResults);
    }

    /**
     * Helper function to print a clean summary table of all results.
     */
    public static void printResultsTable(List<SimulationResult> results) {
        System.out.println(
                "=========================================================================================================");
        System.out.println("                                  FINAL SIMULATION RESULTS SUMMARY");
        System.out.println(
                "=========================================================================================================");
        System.out.printf("| %-15s | %-10s | %-12s | %-10s | %-10s | %-15s | %-15s |%n",
                "Algorithm", "Scenario", "Tasks Comp.", "CPU Idle", "Ctx Switch", "Deadlines Missed", "Avg. Wait Time",
                "Avg. Turnaround");
        System.out.println(
                "|-----------------|------------|--------------|------------|------------|-----------------|-----------------|-----------------|");

        for (SimulationResult r : results) {
            System.out.printf("| %-15s | %-10s | %-12d | %-10d | %-10d | %-15d | %-15.2f | %-15.2f |%n",
                    r.algorithmName,
                    r.scenarioName,
                    r.totalTasksCompleted,
                    r.cpuIdleTime,
                    r.totalContextSwitches,
                    r.totalDeadlineMisses,
                    r.getAverageWaitTime(),
                    r.getAverageTurnaroundTime());
        }
        System.out.println(
                "=========================================================================================================");
    }
}