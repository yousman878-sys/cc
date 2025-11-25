import javax.swing.*;
import javax.swing.border.Border;
import javax.swing.border.CompoundBorder;
import javax.swing.border.EmptyBorder;
import javax.swing.plaf.basic.BasicButtonUI;
import java.awt.*;
import java.util.List;
import java.util.ArrayList;
import java.util.Set;
import java.util.HashSet;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.PrintWriter;
import java.net.Socket;
import java.util.*;

public class client2 {

    // ---------- Constants & Colors ----------
    private static final Color ACCENT = new Color(0x7E3FF2);
    private static final Color ACCENT_SOFT = new Color(0xFBEAFE);
    private static final Color BG = new Color(0xF5F1FA);
    private static final Color PANEL = Color.WHITE;
    private static final Color TEXT_DARK = new Color(0x1F1632);
    private static final Color TEXT_MUTED = new Color(0x7C6C8C);
    private static final Color BORDER = new Color(0xE3D2FB);
    private static final Color GRAD_START = new Color(0x7E3FF2);
    private static final Color GRAD_END = new Color(0xF35C8B);

    // ---------- Networking ----------
    private BufferedReader in;
    private PrintWriter out;
    private Socket socket;

    // ---------- State & Models ----------
    private final JFrame frame = new JFrame("💬 Room Chat");
    private final JTextArea chatArea = new JTextArea();
    private final JTextField topField = new JTextField();
    private final JTextField bottomField = new JTextField();
    private final DefaultListModel<String> discussionModel = new DefaultListModel<>();
    private final JList<String> discussionList = new JList<>(discussionModel);
    private final Map<String, List<String>> history = new HashMap<>();
    private final Map<String, Set<String>> groupMembers = new HashMap<>();
    private final Set<String> unread = new HashSet<>();
    private String username = "";
    private String currentTarget = "";

    // ---------- Constructor (part 1: setup & networking) ----------
    public client2(String server) throws IOException {
        // Look & feel
        try { UIManager.setLookAndFeel(UIManager.getSystemLookAndFeelClassName()); } catch (Exception ignored) {}
        UIManager.put("OptionPane.background", PANEL);
        UIManager.put("Panel.background", PANEL);
        UIManager.put("OptionPane.messageForeground", TEXT_DARK);
        UIManager.put("OptionPane.messageFont", new Font("SansSerif", Font.PLAIN, 13));

        // Connect
        socket = new Socket(server, 1234);
        in = new BufferedReader(new InputStreamReader(socket.getInputStream()));
        out = new PrintWriter(socket.getOutputStream(), true);

        // Minimal chatArea setup
        chatArea.setEditable(false);
        chatArea.setFont(new Font("SansSerif", Font.PLAIN, 14));
        chatArea.setForeground(TEXT_DARK);
        chatArea.setBackground(PANEL);
        chatArea.setLineWrap(true);
        chatArea.setWrapStyleWord(true);
        chatArea.setMargin(new Insets(12, 14, 12, 14));

        topField.setFont(new Font("SansSerif", Font.PLAIN, 14));
        topField.setToolTipText("Rechercher vos amis en ligne");
        bottomField.setFont(new Font("SansSerif", Font.PLAIN, 14));
        bottomField.setToolTipText("Entrée → envoyer un MP au destinataire sélectionné");
        styleTextField(topField); styleTextField(bottomField);

        discussionList.setSelectionMode(ListSelectionModel.MULTIPLE_INTERVAL_SELECTION);
        discussionList.setFixedCellHeight(28);
        discussionList.setBackground(PANEL);
        discussionList.setForeground(TEXT_DARK);
        discussionList.setBorder(new EmptyBorder(0,0,0,0));
        discussionList.setCellRenderer(new ConversationCellRenderer());

        // Actions
        topField.addActionListener(e -> performSearch());
        bottomField.addActionListener(e -> sendMessage());

        // Username input
        username = JOptionPane.showInputDialog(frame, "Entrez votre nom:");
        if (username == null || username.isBlank()) username = "Anonymous" + new Random().nextInt(9999);
        out.println(username);

        // Build UI (part 2)
        buildUI();

        // Window close cleanup
        frame.addWindowListener(new WindowAdapter() {
            @Override public void windowClosing(WindowEvent e) {
                try { if (out!=null) out.close(); if (in!=null) in.close(); if (socket!=null && !socket.isClosed()) socket.close(); }
                catch (IOException ignored) {}
            }
        });

        // Start receiver thread
        new Thread(this::receiveLoop).start();
    }

    // ---------- Part 2: UI (compact, same look) ----------
    private void buildUI() {
        // Header
        JLabel profile = new JLabel(username); profile.setFont(new Font("SansSerif", Font.BOLD, 18)); profile.setForeground(Color.WHITE);
        JLabel status = new JLabel("En ligne"); status.setFont(new Font("SansSerif", Font.PLAIN, 12)); status.setForeground(new Color(255,255,255,200));
        JLabel avatar = new JLabel("💬"); avatar.setFont(new Font("SansSerif", Font.PLAIN, 26));

        JPanel identity = new JPanel(); identity.setOpaque(false); identity.setLayout(new BoxLayout(identity, BoxLayout.Y_AXIS));
        identity.add(avatar); identity.add(Box.createVerticalStrut(6)); identity.add(profile); identity.add(status);

        JButton groupBtn = createGhostButton("Groupes"); JButton helpBtn = createGhostButton("Aide"); JButton castBtn = createPillButton("Cast", ACCENT, Color.WHITE);
        groupBtn.addActionListener(e -> openGroupMenu()); helpBtn.addActionListener(e -> showHelp()); castBtn.addActionListener(e -> showCastDialog());

        JPanel headerButtons = new JPanel(new FlowLayout(FlowLayout.RIGHT,10,0)); headerButtons.setOpaque(false);
        headerButtons.add(groupBtn); headerButtons.add(helpBtn); headerButtons.add(castBtn);

        GradientPanel headerPanel = new GradientPanel(); headerPanel.setLayout(new BorderLayout(16,0)); headerPanel.setBorder(new EmptyBorder(18,22,18,22));
        headerPanel.add(identity, BorderLayout.WEST); headerPanel.add(headerButtons, BorderLayout.EAST);

        // Search
        JButton searchBtn = createPillButton("Rechercher", ACCENT, Color.WHITE); searchBtn.addActionListener(e -> performSearch());
        JPanel searchWrapper = new JPanel(new BorderLayout(10,0)); searchWrapper.setBackground(PANEL);
        searchWrapper.setBorder(new CompoundBorder(new RoundedBorder(32, BORDER), new EmptyBorder(8,18,8,18)));
        JLabel searchIcon = new JLabel("🔍"); searchIcon.setFont(new Font("SansSerif", Font.PLAIN, 18)); searchIcon.setForeground(ACCENT);
        topField.setBorder(BorderFactory.createEmptyBorder()); topField.setOpaque(false);
        searchWrapper.add(searchIcon, BorderLayout.WEST); searchWrapper.add(topField, BorderLayout.CENTER); searchWrapper.add(searchBtn, BorderLayout.EAST);

        JPanel topContainer = new JPanel(); topContainer.setLayout(new BoxLayout(topContainer, BoxLayout.Y_AXIS)); topContainer.setBackground(BG); topContainer.setBorder(new EmptyBorder(12,16,6,16));
        topContainer.add(headerPanel); topContainer.add(Box.createVerticalStrut(8)); topContainer.add(searchWrapper);
        frame.add(topContainer, BorderLayout.NORTH);

        // Left list
        JScrollPane discussionScroll = new JScrollPane(discussionList); discussionScroll.setPreferredSize(new Dimension(260,0));
        discussionScroll.setBorder(new CompoundBorder(new RoundedBorder(24,BORDER), new EmptyBorder(8,4,8,4)));
        JPanel listPanel = new JPanel(new BorderLayout()); listPanel.setBackground(BG); listPanel.setBorder(new EmptyBorder(0,16,16,12));
        JLabel listTitle = new JLabel("Conversations"); listTitle.setFont(new Font("SansSerif", Font.BOLD, 16)); listTitle.setForeground(TEXT_DARK);
        JPanel listHeader = new JPanel(new BorderLayout()); listHeader.setOpaque(false); listHeader.setBorder(new EmptyBorder(0,0,12,0)); listHeader.add(listTitle, BorderLayout.WEST);
        listPanel.add(listHeader, BorderLayout.NORTH); listPanel.add(discussionScroll, BorderLayout.CENTER);
        frame.add(listPanel, BorderLayout.WEST);

        // Center chat card
        JScrollPane chatScroll = new JScrollPane(chatArea); chatScroll.setBorder(new EmptyBorder(0,0,0,0)); chatScroll.getViewport().setBackground(PANEL);
        JPanel chatCard = new JPanel(new BorderLayout()); chatCard.setBackground(PANEL); chatCard.setBorder(new CompoundBorder(new RoundedBorder(22,BORDER), new EmptyBorder(12,12,12,12)));
        chatCard.add(chatScroll, BorderLayout.CENTER);

        bottomField.setPreferredSize(new Dimension(0,42)); bottomField.setBorder(new CompoundBorder(new RoundedBorder(26,BORDER), new EmptyBorder(10,16,10,16))); bottomField.setBackground(PANEL);
        JButton sendBtn = createPillButton("Envoyer", ACCENT, Color.WHITE); sendBtn.addActionListener(e -> sendMessage());
        JPanel bottom = new JPanel(new BorderLayout(8,0)); bottom.setOpaque(false); bottom.setBorder(new EmptyBorder(16,0,0,0)); bottom.add(bottomField, BorderLayout.CENTER); bottom.add(sendBtn, BorderLayout.EAST);
        chatCard.add(bottom, BorderLayout.SOUTH);

        JPanel centerPanel = new JPanel(new BorderLayout()); centerPanel.setOpaque(false); centerPanel.setBorder(new EmptyBorder(16,0,16,16)); centerPanel.add(chatCard, BorderLayout.CENTER);
        frame.add(centerPanel, BorderLayout.CENTER);

        // Finalize frame
        frame.getContentPane().setBackground(BG); frame.setBackground(BG); frame.setSize(950,580); frame.setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE); frame.setVisible(true);

        // Selection listener
        discussionList.addListSelectionListener(e -> { if (!e.getValueIsAdjusting()) { List<String> vals = discussionList.getSelectedValuesList(); if (vals!=null && vals.size()==1) { currentTarget = vals.get(0); showHistory(currentTarget); } } });
    }

    // ---------- Part 3: Network, Groups, Utils (compact) ----------
    private void receiveLoop() {
        try {
            String line;
            while ((line = in.readLine()) != null) {
                if (line.equals("REFUSED")) { JOptionPane.showMessageDialog(frame, "Nom déjà utilisé. Veuillez réessayer."); System.exit(0); }
                else if (line.startsWith("LIST:")) updateDiscussions(line.substring(5));
                else if (line.startsWith("GROUPSYNC:")) processGroupSync(line.substring(10));
                else {
                    String source = detectSource(line);
                    addToHistory(source, line);
if (source.equals(currentTarget)) {
    String msg = line; // <- devient effectively final
    SwingUtilities.invokeLater(() -> chatArea.append(formatMessage(msg) + "\n"));
}
                    else highlightDiscussion(source);
                }
            }
        } catch (IOException e) { SwingUtilities.invokeLater(() -> chatArea.append("❌ Connexion perdue.\n")); }
    }

    private void sendMessage() {
        String msg = bottomField.getText().trim();
        if (msg.isEmpty() || currentTarget==null || currentTarget.isBlank()) return;
        if (currentTarget.startsWith("Groupe:")) { out.println("GRPMSG:" + currentTarget.substring(7) + ":" + msg); addToHistory(currentTarget, "Moi: " + msg); }
        else { out.println("@" + currentTarget + ":" + msg); addToHistory(currentTarget, "Moi: " + msg); }
        bottomField.setText(""); showHistory(currentTarget);
    }

    // Cast / Broadcast / Multicast (kept behavior)
    private void showCastDialog() {
        String[] options = {"Broadcast","Multicast","Annuler"};
        int choice = JOptionPane.showOptionDialog(frame,"Choisissez le type d'envoi :","Cast",JOptionPane.YES_NO_CANCEL_OPTION,JOptionPane.QUESTION_MESSAGE,null,options,options[0]);
        if (choice==0) performBroadcast(); else if (choice==1) performMulticast();
    }

    private void performBroadcast() {
        JTextField msgF = new JTextField(30); styleTextField(msgF);
        JPanel p = new JPanel(new BorderLayout()); p.setBackground(PANEL); p.setBorder(new EmptyBorder(12,12,12,12)); p.add(new JLabel("Message à envoyer à tous les utilisateurs en ligne:"), BorderLayout.NORTH); p.add(msgF, BorderLayout.CENTER);
        int r = JOptionPane.showConfirmDialog(frame,p,"Broadcast",JOptionPane.OK_CANCEL_OPTION,JOptionPane.PLAIN_MESSAGE);
        if (r==JOptionPane.OK_OPTION) { String m = msgF.getText().trim(); if (m.isEmpty()) { JOptionPane.showMessageDialog(frame,"Le message ne peut pas être vide."); return; } sendBroadcastAsPrivateMessages(m); }
    }

    private void performMulticast() {
        List<String> online = new ArrayList<>(); for (int i=0;i<discussionModel.getSize();i++){String it=discussionModel.getElementAt(i); if (!it.startsWith("Groupe:") && !it.equals("Broadcast") && !it.startsWith("Multicast:") && !it.equals(username)) online.add(it);}
        if (online.isEmpty()) { JOptionPane.showMessageDialog(frame,"Aucun utilisateur en ligne."); return; }
        JCheckBox[] boxes = new JCheckBox[online.size()]; for (int i=0;i<online.size();i++) boxes[i]=new JCheckBox(online.get(i));
        JPanel selectionPanel = new JPanel(); selectionPanel.setLayout(new BoxLayout(selectionPanel, BoxLayout.Y_AXIS)); selectionPanel.setBackground(PANEL); selectionPanel.setBorder(new EmptyBorder(12,12,12,12)); selectionPanel.add(new JLabel("Sélectionnez les destinataires:"));
        for (JCheckBox cb: boxes){ cb.setBackground(PANEL); cb.setForeground(TEXT_DARK); cb.setFocusPainted(false); cb.setAlignmentX(Component.LEFT_ALIGNMENT); selectionPanel.add(cb);}
        JScrollPane sp = new JScrollPane(selectionPanel); sp.setPreferredSize(new Dimension(300,200)); sp.getViewport().setBackground(PANEL); sp.setBorder(new CompoundBorder(new RoundedBorder(20,BORDER), new EmptyBorder(6,6,6,6)));
        int res = JOptionPane.showConfirmDialog(frame,sp,"Multicast - Sélection des destinataires",JOptionPane.OK_CANCEL_OPTION,JOptionPane.PLAIN_MESSAGE);
        if (res!=JOptionPane.OK_OPTION) return;
        List<String> recipients = new ArrayList<>(); for (JCheckBox cb: boxes) if (cb.isSelected()) recipients.add(cb.getText()); if (recipients.isEmpty()){ JOptionPane.showMessageDialog(frame,"Veuillez sélectionner au moins un destinataire."); return; }
        JTextField msgField = new JTextField(30); styleTextField(msgField);
        JPanel msgP = new JPanel(new BorderLayout()); msgP.setBackground(PANEL); msgP.setBorder(new EmptyBorder(12,12,12,12)); msgP.add(new JLabel("Message à envoyer:"), BorderLayout.NORTH); msgP.add(msgField, BorderLayout.CENTER);
        int mr = JOptionPane.showConfirmDialog(frame,msgP,"Multicast - Saisie du message",JOptionPane.OK_CANCEL_OPTION,JOptionPane.PLAIN_MESSAGE);
        if (mr==JOptionPane.OK_OPTION){ String m = msgField.getText().trim(); if (m.isEmpty()){ JOptionPane.showMessageDialog(frame,"Le message ne peut pas être vide."); return; } sendMulticastAsPrivateMessages(recipients,m); }
    }

    private void sendBroadcastAsPrivateMessages(String message) {
        List<String> recipients = new ArrayList<>(); for (int i=0;i<discussionModel.getSize();i++){ String item = discussionModel.getElementAt(i); if (!item.startsWith("Groupe:") && !item.equals("Broadcast") && !item.startsWith("Multicast:") && !item.equals(username)) recipients.add(item); }
        if (recipients.isEmpty()){ JOptionPane.showMessageDialog(frame,"Aucun destinataire disponible."); return; }
        for (String r: recipients){ out.println("@"+r+":"+message); addToHistory(r, "Moi: " + message); }
        JOptionPane.showMessageDialog(frame, "Message broadcast envoyé à " + recipients.size() + " utilisateur(s).");
    }

    private void sendMulticastAsPrivateMessages(List<String> recipients, String message) {
        for (String r: recipients){ out.println("@"+r+":"+message); addToHistory(r, "Moi: " + message); }
        JOptionPane.showMessageDialog(frame, "Message multicast envoyé à " + recipients.size() + " utilisateur(s).");
    }

    // Groups: create / edit / helpers (kept behavior, simplified UI construction)
    private void openGroupMenu() {
        String[] options = {"Créer un groupe","Gérer un groupe","Annuler"};
        int choice = JOptionPane.showOptionDialog(frame,"Que souhaitez-vous faire ?","Groupes",JOptionPane.YES_NO_CANCEL_OPTION,JOptionPane.PLAIN_MESSAGE,null,options,options[0]);
        if (choice==0) createGroup(); else if (choice==1) manageExistingGroup();
    }

    private void createGroup() {
        List<String> contacts = getContactsForGroupActions(); if (contacts.isEmpty()){ JOptionPane.showMessageDialog(frame, "Aucun contact disponible pour créer un groupe."); return; }
        List<JCheckBox> boxes = new ArrayList<>(); for (String name: contacts){ JCheckBox b=new JCheckBox(name); styleCheckbox(b); if (name.equals(username)){ b.setSelected(true); b.setEnabled(false);} boxes.add(b);}
        JTextField groupNameField = new JTextField(); styleTextField(groupNameField);
        JPanel panel = new JPanel(); panel.setLayout(new BoxLayout(panel, BoxLayout.Y_AXIS)); panel.setBackground(PANEL); panel.setBorder(new EmptyBorder(14,18,14,18)); panel.add(new JLabel("Nom du groupe :")); panel.add(Box.createVerticalStrut(6)); panel.add(groupNameField); panel.add(Box.createVerticalStrut(12)); panel.add(new JLabel("Sélectionnez les membres :")); panel.add(Box.createVerticalStrut(6));
        JPanel checkboxPanel = new JPanel(); checkboxPanel.setLayout(new BoxLayout(checkboxPanel, BoxLayout.Y_AXIS)); checkboxPanel.setBackground(PANEL); for (JCheckBox cb: boxes){ cb.setAlignmentX(Component.LEFT_ALIGNMENT); checkboxPanel.add(cb);}
        JScrollPane scroll = new JScrollPane(checkboxPanel); scroll.setPreferredSize(new Dimension(320,200)); scroll.getViewport().setBackground(PANEL); scroll.setBorder(new CompoundBorder(new RoundedBorder(18,BORDER), new EmptyBorder(8,8,8,8)));
        panel.add(scroll);
        int result = JOptionPane.showConfirmDialog(frame,panel,"Créer un groupe",JOptionPane.OK_CANCEL_OPTION,JOptionPane.PLAIN_MESSAGE);
        if (result==JOptionPane.OK_OPTION){ String groupName = groupNameField.getText().trim(); List<String> members = new ArrayList<>(); for (JCheckBox cb: boxes) if (cb.isSelected()) members.add(cb.getText()); if (!members.contains(username)) members.add(username); members.removeIf(String::isBlank); if (!groupName.isEmpty() && !members.isEmpty()){ out.println("GROUP:"+groupName+":"+String.join(",",members)); applyGroupMembershipLocally(groupName,new HashSet<>(members)); currentTarget = "Groupe:"+groupName; showHistory(currentTarget);} else { JOptionPane.showMessageDialog(frame, "Veuillez saisir un nom et sélectionner des membres."); } }
    }

    private void manageExistingGroup() {
        List<String> userGroups = new ArrayList<>(); for (Map.Entry<String,Set<String>> e: groupMembers.entrySet()) if (e.getValue().contains(username)) userGroups.add(e.getKey());
        if (userGroups.isEmpty()){ JOptionPane.showMessageDialog(frame, "Vous n'êtes membre d'aucun groupe à modifier."); return; }
        Collections.sort(userGroups);
        String sel = (String) JOptionPane.showInputDialog(frame,"Choisissez un groupe à modifier :","Gérer un groupe",JOptionPane.PLAIN_MESSAGE,null,userGroups.toArray(),userGroups.get(0));
        if (sel==null || sel.isBlank()) return; editGroupMembers(sel);
    }

    private void editGroupMembers(String groupName) {
        Set<String> current = new HashSet<>(groupMembers.getOrDefault(groupName, new HashSet<>())); current.add(username);
        List<String> contacts = getContactsForGroupActions(); if (contacts.isEmpty()){ JOptionPane.showMessageDialog(frame, "Aucun contact disponible."); return; }
        List<JCheckBox> boxes = new ArrayList<>(); for (String c: contacts){ JCheckBox b=new JCheckBox(c); styleCheckbox(b); boolean isMember = current.contains(c); b.setSelected(isMember); if (c.equals(username)){ b.setSelected(true); b.setEnabled(false); } boxes.add(b);}
        JPanel panel = new JPanel(); panel.setLayout(new BoxLayout(panel, BoxLayout.Y_AXIS)); panel.setBackground(PANEL); panel.setBorder(new EmptyBorder(14,18,14,18)); panel.add(new JLabel("Membres du groupe « " + groupName + " » :")); panel.add(Box.createVerticalStrut(8));
        JPanel checkboxPanel = new JPanel(); checkboxPanel.setLayout(new BoxLayout(checkboxPanel, BoxLayout.Y_AXIS)); checkboxPanel.setBackground(PANEL); for (JCheckBox b: boxes){ b.setAlignmentX(Component.LEFT_ALIGNMENT); checkboxPanel.add(b);}
        JScrollPane scroll = new JScrollPane(checkboxPanel); scroll.setPreferredSize(new Dimension(320,220)); scroll.getViewport().setBackground(PANEL); scroll.setBorder(new CompoundBorder(new RoundedBorder(18,BORDER), new EmptyBorder(8,8,8,8)));
        panel.add(scroll);
        int result = JOptionPane.showConfirmDialog(frame,panel,"Modifier le groupe",JOptionPane.OK_CANCEL_OPTION,JOptionPane.PLAIN_MESSAGE); if (result!=JOptionPane.OK_OPTION) return;
        Set<String> desired = new HashSet<>(); for (JCheckBox b: boxes) if (b.isSelected()) desired.add(b.getText()); desired.add(username);
        if (desired.isEmpty()){ JOptionPane.showMessageDialog(frame, "Un groupe doit contenir au moins un membre."); return; }
        List<String> toAdd = new ArrayList<>(); for (String m: desired) if (!current.contains(m)) toAdd.add(m);
        List<String> toRemove = new ArrayList<>(); for (String m: current) if (!desired.contains(m)) toRemove.add(m);
        if (toAdd.isEmpty() && toRemove.isEmpty()){ JOptionPane.showMessageDialog(frame, "Aucun changement à appliquer."); return; }
        if (!toAdd.isEmpty()) out.println("GROUP_UPDATE:"+groupName+":ADD:"+String.join(",",toAdd));
        if (!toRemove.isEmpty()) out.println("GROUP_UPDATE:"+groupName+":REMOVE:"+String.join(",",toRemove));
        Set<String> updated = new HashSet<>(current); updated.addAll(toAdd); updated.removeAll(toRemove); applyGroupMembershipLocally(groupName, updated);
    }

    private List<String> getContactsForGroupActions() { List<String> contacts = new ArrayList<>(); for (int i=0;i<discussionModel.getSize();i++){ String entry = discussionModel.getElementAt(i); if (!entry.startsWith("Groupe:") && !entry.equals("Broadcast") && !entry.startsWith("Multicast:")) contacts.add(entry); } if (!contacts.contains(username)) contacts.add(username); return contacts; }

    private void applyGroupMembershipLocally(String groupName, Set<String> members) {
        SwingUtilities.invokeLater(() -> {
            groupMembers.put(groupName, new HashSet<>(members));
            String key = "Groupe:" + groupName; boolean containsUser = members.contains(username); boolean alreadyPresent = discussionModel.contains(key);
            if (containsUser && !alreadyPresent) { discussionModel.addElement(key); history.putIfAbsent(key, new ArrayList<>()); }
            else if (!containsUser && alreadyPresent) removeDiscussion(key);
            discussionList.repaint();
        });
    }

    // Helpers: history, UI utils, detection
    private void removeDiscussion(String key){ int idx = discussionModel.indexOf(key); if (idx>=0) discussionModel.remove(idx); history.remove(key); if (key.equals(currentTarget)){ currentTarget=""; chatArea.setText(""); } }
    private void addToHistory(String target, String msg){ history.computeIfAbsent(target, k->new ArrayList<>()).add(msg); }
    private void showHistory(String target){ chatArea.setText(""); for (String m: history.getOrDefault(target, new ArrayList<>())) chatArea.append(formatMessage(m)+"\n"); unread.remove(target); discussionList.repaint(); }
    private void highlightDiscussion(String target){ if (target==null || target.isBlank()) return; unread.add(target); discussionList.repaint(); }
    private String formatMessage(String msg){ if (msg.startsWith("Moi")) return "→ " + msg; return "← " + msg; }

    private String detectSource(String msg){ if (msg.startsWith("[")){ int end = msg.indexOf("]"); if (end>1) return "Groupe:" + msg.substring(1,end); } else if (msg.startsWith("[Broadcast]")) return "Broadcast"; else if (msg.startsWith("[Multicast]")){ if (currentTarget!=null && currentTarget.startsWith("Multicast:")) return currentTarget; return "Multicast"; } else if (msg.contains(":")) return msg.split(":")[0]; return "Inconnu"; }

    private void updateDiscussions(String list){ SwingUtilities.invokeLater(() -> { for (String name: list.split(",")){ if (!name.equals(username) && !discussionModel.contains(name)){ discussionModel.addElement(name); history.put(name, new ArrayList<>()); } } }); }

    private void processGroupSync(String payload){ String groupName; Set<String> members = new HashSet<>(); boolean membershipProvided = payload.contains(":"); if (membershipProvided){ String[] parts = payload.split(":",2); groupName = parts[0]; if (parts.length>1 && !parts[1].isBlank()){ for (String t: parts[1].split(",")){ String trimmed = t.trim(); if (!trimmed.isEmpty()) members.add(trimmed); } } } else { groupName = payload.trim(); if (groupName.isEmpty()) return; Set<String> known = groupMembers.get(groupName); if (known!=null && !known.isEmpty()) members.addAll(known); else members.add(username); } if (!membershipProvided && members.isEmpty()) members.add(username); applyGroupMembershipLocally(groupName,members); }

    // UI small helpers
    private JButton createPillButton(String text, Color bg, Color fg){ RoundedButton btn = new RoundedButton(text); btn.setFocusPainted(false); btn.setUI(new BasicButtonUI()); btn.setContentAreaFilled(false); btn.setBorderPainted(false); btn.setForeground(fg); btn.setBackground(bg); btn.setFont(new Font("SansSerif", Font.BOLD, 13)); btn.setBorder(new CompoundBorder(new RoundedBorder(26, new Color(bg.getRed(), bg.getGreen(), bg.getBlue(), 90)), new EmptyBorder(8,18,8,18))); btn.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR)); btn.setOpaque(true);
        Color base = bg; Color hover = lightenColor(bg,0.12f); Color pressed = darkenColor(bg,0.12f);
        btn.addMouseListener(new MouseAdapter(){ @Override public void mouseEntered(MouseEvent e){ btn.setBackground(hover);} @Override public void mouseExited(MouseEvent e){ btn.setBackground(base);} @Override public void mousePressed(MouseEvent e){ btn.setBackground(pressed);} @Override public void mouseReleased(MouseEvent e){ if (btn.contains(e.getPoint())) btn.setBackground(hover); else btn.setBackground(base);} });
        return btn; }

    private JButton createGhostButton(String text){ RoundedButton btn = new RoundedButton(text); btn.setFocusPainted(false); btn.setContentAreaFilled(false); btn.setForeground(Color.WHITE); btn.setFont(new Font("SansSerif", Font.PLAIN, 13)); btn.setBorder(new CompoundBorder(new RoundedBorder(26, new Color(255,255,255,180)), new EmptyBorder(8,16,8,16))); btn.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR)); btn.setOpaque(false);
        btn.addMouseListener(new MouseAdapter(){ @Override public void mouseEntered(MouseEvent e){ btn.setContentAreaFilled(true); btn.setOpaque(true); btn.setBackground(new Color(255,255,255,40)); } @Override public void mouseExited(MouseEvent e){ btn.setContentAreaFilled(false); btn.setOpaque(false); btn.setBackground(new Color(0,0,0,0)); } @Override public void mousePressed(MouseEvent e){ btn.setContentAreaFilled(true); btn.setBackground(new Color(255,255,255,70)); } @Override public void mouseReleased(MouseEvent e){ if (!btn.contains(e.getPoint())){ btn.setContentAreaFilled(false); btn.setOpaque(false);} else { btn.setContentAreaFilled(true); btn.setOpaque(true); btn.setBackground(new Color(255,255,255,40)); } } });
        return btn; }

    private void styleTextField(JTextField f){ f.setForeground(TEXT_DARK); f.setCaretColor(ACCENT); f.setBackground(PANEL); f.setBorder(new CompoundBorder(new RoundedBorder(22,BORDER), new EmptyBorder(8,12,8,12))); }
    private void styleCheckbox(AbstractButton box){ box.setBackground(PANEL); box.setForeground(TEXT_DARK); box.setFocusPainted(false); box.setOpaque(false); }

    private Color lightenColor(Color color, float fraction){ fraction = Math.min(1f, Math.max(0f, fraction)); int r = color.getRed() + Math.round((255 - color.getRed()) * fraction); int g = color.getGreen() + Math.round((255 - color.getGreen()) * fraction); int b = color.getBlue() + Math.round((255 - color.getBlue()) * fraction); return new Color(r,g,b,color.getAlpha()); }
    private Color darkenColor(Color color, float fraction){ fraction = Math.min(1f, Math.max(0f, fraction)); int r = Math.round(color.getRed() * (1 - fraction)); int g = Math.round(color.getGreen() * (1 - fraction)); int b = Math.round(color.getBlue() * (1 - fraction)); return new Color(r,g,b,color.getAlpha()); }

    // Small UI classes
    private static class RoundedBorder implements Border {
        private final int radius; private final Color lineColor; RoundedBorder(int radius, Color lineColor){ this.radius = radius; this.lineColor = lineColor; }
        @Override public Insets getBorderInsets(Component c){ return new Insets(6,10,6,10); }
        @Override public boolean isBorderOpaque(){ return false; }
        @Override public void paintBorder(Component c, Graphics g, int x, int y, int width, int height){ if (lineColor==null) return; Graphics2D g2 = (Graphics2D) g.create(); g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON); g2.setColor(lineColor); g2.drawRoundRect(x,y,width-1,height-1,radius,radius); g2.dispose(); }
    }

    private static class GradientPanel extends JPanel { GradientPanel(){ setOpaque(false); } @Override protected void paintComponent(Graphics g){ super.paintComponent(g); Graphics2D g2 = (Graphics2D) g.create(); g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON); GradientPaint paint = new GradientPaint(0,0,GRAD_START,getWidth(),getHeight(),GRAD_END); g2.setPaint(paint); g2.fillRoundRect(0,0,getWidth(),getHeight(),32,32); g2.dispose(); } @Override public boolean isOpaque(){ return false; } }

    private class ConversationCellRenderer extends DefaultListCellRenderer { @Override public Component getListCellRendererComponent(JList<?> list, Object value, int index, boolean isSelected, boolean cellHasFocus){ JLabel label = (JLabel) super.getListCellRendererComponent(list, value, index, isSelected, cellHasFocus); label.setOpaque(true); label.setBorder(new EmptyBorder(8,14,8,14)); String text = value!=null?value.toString():""; boolean isUnread = unread.contains(text);
            if (isSelected){ label.setBackground(ACCENT_SOFT); label.setForeground(TEXT_DARK); label.setFont(label.getFont().deriveFont(Font.BOLD)); }
            else if (isUnread){ label.setBackground(lightenColor(ACCENT_SOFT,0.08f)); label.setForeground(ACCENT); label.setFont(label.getFont().deriveFont(Font.BOLD)); }
            else { label.setBackground(PANEL); label.setForeground(TEXT_DARK); label.setFont(label.getFont().deriveFont(Font.PLAIN)); }
            return label; }
    }
private void performSearch() {
    String query = topField.getText().trim().toLowerCase();
    if (query.isEmpty()) {
        JOptionPane.showMessageDialog(frame, "Veuillez entrer un texte à rechercher.");
        return;
    }

    for (int i = 0; i < discussionModel.getSize(); i++) {
        String item = discussionModel.getElementAt(i).toLowerCase();
        if (item.contains(query)) {
            discussionList.setSelectedIndex(i);
            discussionList.ensureIndexIsVisible(i);
            return;
        }
    }

    JOptionPane.showMessageDialog(frame, "Aucun résultat trouvé pour : " + query);
}
    private void showHelp() {
        // message clearer with new lines
        String msg = "📘 Aide — Utilisation de l'application Room Chat\n\n" +
                "• Sélectionnez un utilisateur dans la liste pour discuter en privé.\n" +
                "• Cliquez sur 'Créer un groupe' pour ouvrir un salon multi-utilisateurs.\n" +
                "• Pour envoyer un message multicast ou broadcast, utilisez la barre du haut :\n" +
                "    - #nom1,nom2: message  → discussion Multicast\n" +
                "    - #ALL: message        → message Broadcast\n\n" +
                "• Les discussions contenant des messages non lus sont surlignées.\n" +
                "• Dans un groupe, ouvrez le menu des options pour ajouter/supprimer des membres.\n" +
                "• Vous pouvez modifier les membres d’un groupe à tout moment.\n";
        JOptionPane.showMessageDialog(frame, msg, "Aide", JOptionPane.INFORMATION_MESSAGE);
    }

    public static void main(String[] args) throws Exception { new client2("127.0.0.1"); }

    // ---- RoundedButton class (replaces JButton for rounded visuals) ----
    class RoundedButton extends JButton {
        private static final int RADIUS = 18;

        public RoundedButton(String text) {
            super(text);
            setFocusPainted(false);
            setContentAreaFilled(false);
            setOpaque(false);
            setBorder(new EmptyBorder(8, 14, 8, 14));
            setHorizontalAlignment(SwingConstants.CENTER);
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);

            Color base = getBackground();
            if (base == null) base = new Color(240, 240, 240);
            Color fill;
            if (!isEnabled()) fill = base.brighter();
            else if (getModel().isPressed()) fill = base.darker();
            else if (getModel().isRollover()) fill = lightenColor(base, 0.06f);
            else fill = base;

            g2.setColor(fill);
            g2.fillRoundRect(0, 0, getWidth(), getHeight(), RADIUS, RADIUS);

            // paint text and icon
            g2.setColor(getForeground());
            FontMetrics fm = g2.getFontMetrics(getFont());
            String text = getText();
            if (text != null && !text.isEmpty()) {
                int textWidth = fm.stringWidth(text);
                int textHeight = fm.getAscent();
                int x = (getWidth() - textWidth) / 2;
                int y = (getHeight() + textHeight) / 2 - 3;
                g2.setFont(getFont());
                g2.drawString(text, x, y);
            }

            g2.dispose();
        }

        @Override
        public Dimension getPreferredSize() {
            Dimension d = super.getPreferredSize();
            d.height = Math.max(d.height, 28);
            d.width = Math.max(d.width, 60);
            return d;
        }
    }
}
