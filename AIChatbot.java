import javax.swing.*;
import java.awt.*;
import java.awt.event.*;
import java.io.*;
import java.util.*;
import java.util.List;
 
/**
 * ============================================================
 *  AI CHATBOT (Java + Swing GUI)
 * ============================================================
 *  Features:
 *   - Rule-based + lightweight NLP intent matching
 *     (tokenization, stop-word removal, keyword scoring,
 *      Jaccard similarity between user input and trained patterns)
 *   - FAQ "training data" loaded from an external file (faq.txt),
 *     auto-created with sensible defaults if missing
 *   - Learns new Q&A pairs at runtime and appends them to faq.txt
 *   - Swing GUI chat window for real-time interaction
 *   - Console fallback if a GUI cannot be created (headless env)
 * ============================================================
 */
public class AIChatbot {
 
    public static void main(String[] args) {
        ChatEngine engine = new ChatEngine("faq.txt");
        if (GraphicsEnvironment.isHeadless()) {
            runConsole(engine);
        } else {
            SwingUtilities.invokeLater(() -> new ChatWindow(engine).setVisible(true));
        }
    }
 
    private static void runConsole(ChatEngine engine) {
        System.out.println("=== AI Chatbot (console mode - no display detected) ===");
        System.out.println("Type 'exit' to quit, or 'learn: <question> => <answer>' to teach me.");
        Scanner sc = new Scanner(System.in);
        while (true) {
            System.out.print("You: ");
            String input = sc.nextLine();
            if (input.equalsIgnoreCase("exit")) break;
            System.out.println("Bot: " + handleInput(engine, input));
        }
        sc.close();
    }
 
    /** Shared logic for both GUI and console: detects teaching commands, else asks the engine to respond. */
    static String handleInput(ChatEngine engine, String text) {
        if (text.toLowerCase().startsWith("learn:") && text.contains("=>")) {
            String[] parts = text.substring(6).split("=>", 2);
            if (parts.length == 2) {
                engine.teach(parts[0].trim(), parts[1].trim());
                return "Got it! I've learned how to respond to that.";
            }
            return "To teach me, use the format: learn: <question> => <answer>";
        }
        return engine.respond(text);
    }
}
 
/* ================= NLP PROCESSOR ================= */
class NLPProcessor {
 
    private static final Set<String> STOP_WORDS = new HashSet<>(Arrays.asList(
            "a", "an", "the", "is", "are", "am", "do", "does", "did", "of", "to", "for",
            "in", "on", "at", "and", "or", "i", "you", "my", "me", "please", "can", "could",
            "would", "will", "it", "this", "that", "how", "what", "when", "where"
    ));
 
    /** Lower-cases, strips punctuation, tokenizes, removes stop words. */
    public static Set<String> tokenize(String text) {
        String cleaned = text.toLowerCase().replaceAll("[^a-z0-9\\s]", " ");
        String[] words = cleaned.trim().split("\\s+");
        Set<String> tokens = new HashSet<>();
        for (String w : words) {
            if (!w.isEmpty() && !STOP_WORDS.contains(w)) tokens.add(w);
        }
        return tokens;
    }
 
    /** Jaccard similarity between two token sets: |intersection| / |union|. */
    public static double similarity(Set<String> a, Set<String> b) {
        if (a.isEmpty() || b.isEmpty()) return 0.0;
        Set<String> intersection = new HashSet<>(a);
        intersection.retainAll(b);
        Set<String> union = new HashSet<>(a);
        union.addAll(b);
        return (double) intersection.size() / union.size();
    }
}
 
/* ================= INTENT (a trained FAQ entry) ================= */
class Intent {
    private final List<String> patterns = new ArrayList<>(); // example phrasings
    private final List<Set<String>> patternTokens = new ArrayList<>();
    private final String response;
 
    public Intent(List<String> patterns, String response) {
        this.response = response;
        for (String p : patterns) {
            this.patterns.add(p);
            this.patternTokens.add(NLPProcessor.tokenize(p));
        }
    }
 
    public double bestScore(Set<String> inputTokens) {
        double best = 0.0;
        for (Set<String> pt : patternTokens) {
            best = Math.max(best, NLPProcessor.similarity(inputTokens, pt));
        }
        return best;
    }
 
    public String getResponse() { return response; }
    public List<String> getPatterns() { return patterns; }
}
 
/* ================= CHAT ENGINE ================= */
class ChatEngine {
    private final List<Intent> intents = new ArrayList<>();
    private final String faqFile;
    private static final double CONFIDENCE_THRESHOLD = 0.2;
 
    public ChatEngine(String faqFile) {
        this.faqFile = faqFile;
        loadTrainingData();
    }
 
    /** Loads Q&A "training data" from file; creates defaults if file absent. */
    private void loadTrainingData() {
        File file = new File(faqFile);
        if (!file.exists()) {
            createDefaultFaqFile(file);
        }
        Map<String, List<String>> grouped = new LinkedHashMap<>();
        try (BufferedReader br = new BufferedReader(new FileReader(file))) {
            String line;
            while ((line = br.readLine()) != null) {
                line = line.trim();
                if (line.isEmpty() || line.startsWith("#")) continue;
                String[] parts = line.split("\\|", 2);
                if (parts.length != 2) continue;
                String pattern = parts[0].trim();
                String response = parts[1].trim();
                grouped.computeIfAbsent(response, k -> new ArrayList<>()).add(pattern);
            }
        } catch (IOException e) {
            System.out.println("Could not read FAQ file: " + e.getMessage());
        }
        for (Map.Entry<String, List<String>> e : grouped.entrySet()) {
            intents.add(new Intent(e.getValue(), e.getKey()));
        }
    }
 
    private void createDefaultFaqFile(File file) {
        String[] defaults = {
            "# Format: pattern|response  (multiple patterns can share one response)",
            "hello|Hello! How can I help you today?",
            "hi|Hello! How can I help you today?",
            "hey there|Hello! How can I help you today?",
            "what is your name|I'm a Java-based AI chatbot assistant.",
            "who are you|I'm a Java-based AI chatbot assistant.",
            "what can you do|I can answer frequently asked questions, chat with you, and learn new answers.",
            "help|I can answer FAQs. Try asking about hours, pricing, returns, or just say hi!",
            "what are your business hours|We are open Monday to Friday, 9 AM to 6 PM.",
            "when are you open|We are open Monday to Friday, 9 AM to 6 PM.",
            "how much does it cost|Our standard plan starts at $19.99 per month.",
            "what is the price|Our standard plan starts at $19.99 per month.",
            "how do i reset my password|Go to the login page and click 'Forgot Password' to reset it.",
            "what is your refund policy|We offer a full refund within 30 days of purchase.",
            "how do i contact support|You can email support@example.com or call our hotline.",
            "thank you|You're welcome! Is there anything else I can help with?",
            "thanks|You're welcome! Is there anything else I can help with?",
            "bye|Goodbye! Have a great day!",
            "goodbye|Goodbye! Have a great day!"
        };
        try (PrintWriter pw = new PrintWriter(new FileWriter(file))) {
            for (String line : defaults) pw.println(line);
        } catch (IOException e) {
            System.out.println("Could not create default FAQ file: " + e.getMessage());
        }
    }
 
    /** Appends a newly learned pattern/response pair and reloads intents. */
    public void teach(String pattern, String response) {
        try (PrintWriter pw = new PrintWriter(new FileWriter(faqFile, true))) {
            pw.println(pattern.trim() + "|" + response.trim());
        } catch (IOException e) {
            System.out.println("Could not save new knowledge: " + e.getMessage());
            return;
        }
        intents.clear();
        loadTrainingData();
    }
 
    /** Core NLP matching: scores user input against every trained intent. */
    public String respond(String userInput) {
        Set<String> inputTokens = NLPProcessor.tokenize(userInput);
        Intent bestIntent = null;
        double bestScore = 0.0;
 
        for (Intent intent : intents) {
            double score = intent.bestScore(inputTokens);
            if (score > bestScore) {
                bestScore = score;
                bestIntent = intent;
            }
        }
 
        if (bestIntent != null && bestScore >= CONFIDENCE_THRESHOLD) {
            return bestIntent.getResponse();
        }
        return "I'm not sure I understand. Could you rephrase, or teach me using 'learn: <question> => <answer>'?";
    }
}
 
/* ================= SWING GUI ================= */
class ChatWindow extends JFrame {
    private final ChatEngine engine;
    private final JTextArea chatArea = new JTextArea();
    private final JTextField inputField = new JTextField();
 
    public ChatWindow(ChatEngine engine) {
        super("Java AI Chatbot");
        this.engine = engine;
        buildUI();
    }
 
    private void buildUI() {
        setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        setSize(520, 620);
        setLocationRelativeTo(null);
        setLayout(new BorderLayout(8, 8));
 
        chatArea.setEditable(false);
        chatArea.setLineWrap(true);
        chatArea.setWrapStyleWord(true);
        chatArea.setFont(new Font("SansSerif", Font.PLAIN, 14));
        appendMessage("Bot", "Hi! Ask me anything, or type 'learn: <question> => <answer>' to teach me something new.");
 
        JScrollPane scrollPane = new JScrollPane(chatArea);
        add(scrollPane, BorderLayout.CENTER);
 
        JPanel inputPanel = new JPanel(new BorderLayout(5, 5));
        inputField.addActionListener(this::handleSend);
        JButton sendButton = new JButton("Send");
        sendButton.addActionListener(this::handleSend);
 
        inputPanel.add(inputField, BorderLayout.CENTER);
        inputPanel.add(sendButton, BorderLayout.EAST);
        inputPanel.setBorder(BorderFactory.createEmptyBorder(8, 8, 8, 8));
        add(inputPanel, BorderLayout.SOUTH);
    }
 
    private void handleSend(ActionEvent e) {
        String text = inputField.getText().trim();
        if (text.isEmpty()) return;
        appendMessage("You", text);
        inputField.setText("");
 
        String reply = AIChatbot.handleInput(engine, text);
        appendMessage("Bot", reply);
    }
 
    private void appendMessage(String speaker, String message) {
        chatArea.append(speaker + ": " + message + "\n\n");
        chatArea.setCaretPosition(chatArea.getDocument().getLength());
    }
}