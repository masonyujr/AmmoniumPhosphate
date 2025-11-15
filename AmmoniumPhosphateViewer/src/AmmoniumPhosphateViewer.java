import javax.swing.*;
import javax.swing.event.ChangeEvent;
import javax.swing.event.ChangeListener;
import java.awt.*;
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import java.awt.geom.Ellipse2D;
import java.awt.BasicStroke;
import java.awt.RenderingHints;
import java.awt.Point;

/**
 * AmmoniumPhosphateViewer.java
 *
 * Java 7 compatible Swing program that shows a rotating 3D ball-and-stick
 * model of diammonium hydrogen phosphate fertilizer:
 *
 *   (NH4)2HPO4
 *
 * Atoms:
 *   P: 1 (index 0)
 *   O: 4 (indices 1..4)
 *   N: 2 (indices 5..6)
 *   H: 9 (indices 7..15)
 *
 * Connectivity (idealized):
 *   - P at center, tetrahedral PO4 group:
 *       P–O1  (double bond, P=O)
 *       P–O2  (single), O2–H  (hydroxyl)
 *       P–O3  (single), O3–N1 (to first NH4+)
 *       P–O4  (single), O4–N2 (to second NH4+)
 *
 *   - N1 with 4 hydrogens (NH4+)
 *   - N2 with 4 hydrogens (NH4+)
 *
 * Valences:
 *   - P: 4 bonds
 *   - O: 2 bonds each
 *   - N: 4 bonds each (ammonium)
 *   - H: 1 bond
 *
 * Animation:
 *   - Background Thread for rotation.
 *   - JSlider for speed.
 *   - Pause / Resume button.
 */
public class AmmoniumPhosphateViewer extends JFrame {

    public AmmoniumPhosphateViewer() {
        super("Diammonium Hydrogen Phosphate (NH4)2HPO4 — Rotating Model");

        setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        setSize(900, 700);
        setLocationRelativeTo(null);
        getContentPane().setLayout(new BorderLayout());

        final MoleculePanel panel = new MoleculePanel();
        getContentPane().add(panel, BorderLayout.CENTER);

        // Controls at bottom
        JPanel controls = new JPanel(new FlowLayout(FlowLayout.LEFT));
        controls.add(new JLabel("Rotate speed:"));

        final JSlider speedSlider = new JSlider(1, 100, 30);
        speedSlider.setPreferredSize(new Dimension(200, 20));
        controls.add(speedSlider);

        final JButton pauseButton = new JButton("Pause");
        controls.add(pauseButton);

        pauseButton.addActionListener(new ActionListener() {
            public void actionPerformed(ActionEvent e) {
                if (panel.isRunning()) {
                    panel.stopAnimation();
                    pauseButton.setText("Resume");
                } else {
                    panel.startAnimation();
                    pauseButton.setText("Pause");
                }
            }
        });

        speedSlider.addChangeListener(new ChangeListener() {
            public void stateChanged(ChangeEvent e) {
                panel.setSpeed(speedSlider.getValue());
            }
        });

        getContentPane().add(controls, BorderLayout.SOUTH);

        setVisible(true);
        panel.startAnimation();
    }

    public static void main(String[] args) {
        // Launch on EDT
        SwingUtilities.invokeLater(new Runnable() {
            public void run() {
                new AmmoniumPhosphateViewer();
            }
        });
    }

    /**
     * Panel that draws and animates the (NH4)2HPO4 molecule.
     */
    static class MoleculePanel extends JPanel {

        // Atom coordinates: atoms[index][x,y,z]
        private double[][] atoms;
        private String[] labels;

        // Bonds: pairs of atom indices
        private int[][] bonds;
        // Bond order: 1 = single, 2 = double
        private int[] bondOrder;

        // Index mapping:
        //
        // 0: P
        // 1: O1 (P=O)
        // 2: O2 (P–O–H)
        // 3: O3 (P–O–N1)
        // 4: O4 (P–O–N2)
        // 5: N1 (NH4+)
        // 6: N2 (NH4+)
        //
        // H atoms (7..15):
        //   N1: 7, 8, 9, 10
        //   N2: 11, 12, 13, 14
        //   O2: 15 (hydroxyl H)
        //
        // Bonds (15 total):
        //   P–O1 (double)
        //   P–O2, P–O3, P–O4 (single)
        //   O2–H (single)
        //   O3–N1, O4–N2 (single)
        //   N1–4H, N2–4H (single)

        private volatile boolean running = false;
        private Thread animator;
        private double angleX = 0.0;
        private double angleY = 0.0;
        private double angleZ = 0.0;
        private int speed = 30; // slider value

        public MoleculePanel() {
            setBackground(Color.WHITE);
            setPreferredSize(new Dimension(800, 600));

            atoms = new double[16][3];
            labels = new String[16];

            buildAtoms();
            buildBonds();
        }

        private void buildAtoms() {
            // Place P at center
            atoms[0][0] = 0.0;
            atoms[0][1] = 0.0;
            atoms[0][2] = 0.0;
            labels[0] = "P";

            // Tetrahedral-ish arrangement of O's around P
            double r = 80.0;

            // O1 (P=O), up
            atoms[1][0] = 0.0;
            atoms[1][1] =  r;
            atoms[1][2] = 10.0;
            labels[1] = "O";

            // O2 (P–O–H), down
            atoms[2][0] = 0.0;
            atoms[2][1] = -r;
            atoms[2][2] = -10.0;
            labels[2] = "O";

            // O3 (P–O–N1), right-front
            atoms[3][0] =  r;
            atoms[3][1] =  0.0;
            atoms[3][2] =  20.0;
            labels[3] = "O";

            // O4 (P–O–N2), left-back
            atoms[4][0] = -r;
            atoms[4][1] =  0.0;
            atoms[4][2] = -20.0;
            labels[4] = "O";

            // N1 beyond O3
            atoms[5][0] = r + 60.0;
            atoms[5][1] = 0.0;
            atoms[5][2] = 30.0;
            labels[5] = "N";

            // N2 beyond O4
            atoms[6][0] = -r - 60.0;
            atoms[6][1] = 0.0;
            atoms[6][2] = -30.0;
            labels[6] = "N";

            // Hydrogens around N1 (indices 7..10)
            placeAmmoniumHydrogens(5, new int[]{7, 8, 9, 10});

            // Hydrogens around N2 (indices 11..14)
            placeAmmoniumHydrogens(6, new int[]{11, 12, 13, 14});

            // Hydroxyl H on O2 (index 15)
            {
                double ox = atoms[2][0];
                double oy = atoms[2][1];
                double oz = atoms[2][2];

                // Direction roughly away from P outward
                double vx = ox - atoms[0][0];
                double vy = oy - atoms[0][1];
                double vz = oz - atoms[0][2];
                double len = Math.sqrt(vx * vx + vy * vy + vz * vz);
                if (len == 0.0) len = 1.0;

                double dist = 40.0;
                double hx = ox + vx / len * dist;
                double hy = oy + vy / len * dist;
                double hz = oz + vz / len * dist;

                atoms[15][0] = hx;
                atoms[15][1] = hy;
                atoms[15][2] = hz;
                labels[15] = "H";
            }
        }

        /**
         * Place four hydrogens approximately tetrahedrally around an N atom.
         */
        private void placeAmmoniumHydrogens(int nIndex, int[] hIndices) {
            double nx = atoms[nIndex][0];
            double ny = atoms[nIndex][1];
            double nz = atoms[nIndex][2];

            double dist = 40.0;

            // Four directions around N:
            double[][] dirs = new double[][] {
                {  1.0,  1.0,  1.0 },
                { -1.0,  1.0, -1.0 },
                {  1.0, -1.0, -1.0 },
                { -1.0, -1.0,  1.0 }
            };

            for (int i = 0; i < 4; i++) {
                int hi = hIndices[i];
                double vx = dirs[i][0];
                double vy = dirs[i][1];
                double vz = dirs[i][2];
                double len = Math.sqrt(vx * vx + vy * vy + vz * vz);
                if (len == 0.0) len = 1.0;
                vx /= len; vy /= len; vz /= len;

                atoms[hi][0] = nx + vx * dist;
                atoms[hi][1] = ny + vy * dist;
                atoms[hi][2] = nz + vz * dist;
                labels[hi] = "H";
            }
        }

        private void buildBonds() {
            // 15 bonds total:
            //  P–O: 4 (one double, three single)
            //  O2–H: 1
            //  O3–N1, O4–N2: 2
            //  N1–4H + N2–4H: 8

            bonds = new int[15][2];
            bondOrder = new int[15];

            int k = 0;

            // P–O1 (double)
            bonds[k][0] = 0; bonds[k][1] = 1; bondOrder[k] = 2; k++;

            // P–O2, P–O3, P–O4 (single)
            bonds[k][0] = 0; bonds[k][1] = 2; bondOrder[k] = 1; k++;
            bonds[k][0] = 0; bonds[k][1] = 3; bondOrder[k] = 1; k++;
            bonds[k][0] = 0; bonds[k][1] = 4; bondOrder[k] = 1; k++;

            // O2–H (hydroxyl)
            bonds[k][0] = 2; bonds[k][1] = 15; bondOrder[k] = 1; k++;

            // O3–N1, O4–N2
            bonds[k][0] = 3; bonds[k][1] = 5; bondOrder[k] = 1; k++;
            bonds[k][0] = 4; bonds[k][1] = 6; bondOrder[k] = 1; k++;

            // N1–H (7..10)
            bonds[k][0] = 5; bonds[k][1] = 7;  bondOrder[k] = 1; k++;
            bonds[k][0] = 5; bonds[k][1] = 8;  bondOrder[k] = 1; k++;
            bonds[k][0] = 5; bonds[k][1] = 9;  bondOrder[k] = 1; k++;
            bonds[k][0] = 5; bonds[k][1] = 10; bondOrder[k] = 1; k++;

            // N2–H (11..14)
            bonds[k][0] = 6; bonds[k][1] = 11; bondOrder[k] = 1; k++;
            bonds[k][0] = 6; bonds[k][1] = 12; bondOrder[k] = 1; k++;
            bonds[k][0] = 6; bonds[k][1] = 13; bondOrder[k] = 1; k++;
            bonds[k][0] = 6; bonds[k][1] = 14; bondOrder[k] = 1; k++;
            // k should now be 15
        }

        public void setSpeed(int s) {
            this.speed = s;
        }

        public boolean isRunning() {
            return running;
        }

        public void startAnimation() {
            if (running) return;
            running = true;

            animator = new Thread(new Runnable() {
                public void run() {
                    long prev = System.currentTimeMillis();
                    while (running) {
                        long now = System.currentTimeMillis();
                        double dt = (now - prev) / 1000.0;
                        prev = now;

                        double degPerSec = speed * 0.6;

                        angleY += Math.toRadians(degPerSec * dt);
                        angleX += Math.toRadians(degPerSec * 0.4 * dt);
                        angleZ += Math.toRadians(degPerSec * 0.2 * dt);

                        repaint();

                        try {
                            Thread.sleep(16); // ~60 FPS
                        } catch (InterruptedException ex) {
                            // ignore
                        }
                    }
                }
            });
            animator.setDaemon(true);
            animator.start();
        }

        public void stopAnimation() {
            running = false;
            if (animator != null) {
                animator.interrupt();
                animator = null;
            }
        }

        /**
         * Rotate point (x, y, z) by Euler angles.
         */
        private double[] rotate(double x, double y, double z) {
            // Rotate around X
            double cosa = Math.cos(angleX);
            double sina = Math.sin(angleX);
            double y1 = y * cosa - z * sina;
            double z1 = y * sina + z * cosa;
            double x1 = x;

            // Rotate around Y
            double cosb = Math.cos(angleY);
            double sinb = Math.sin(angleY);
            double x2 = x1 * cosb + z1 * sinb;
            double z2 = -x1 * sinb + z1 * cosb;
            double y2 = y1;

            // Rotate around Z
            double cosc = Math.cos(angleZ);
            double sinc = Math.sin(angleZ);
            double x3 = x2 * cosc - y2 * sinc;
            double y3 = x2 * sinc + y2 * cosc;
            double z3 = z2;

            return new double[] { x3, y3, z3 };
        }

        /**
         * Simple perspective projection.
         */
        private Point project(double x, double y, double z, int w, int h) {
            double fov = 1000.0;
            double zpos = z + 800.0;
            double sx = (x * (fov / zpos)) + w / 2.0;
            double sy = (-y * (fov / zpos)) + h / 2.0;
            return new Point((int) sx, (int) sy);
        }

        protected void paintComponent(Graphics g) {
            super.paintComponent(g);

            Graphics2D g2 = (Graphics2D) g;
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING,
                                RenderingHints.VALUE_ANTIALIAS_ON);

            int w = getWidth();
            int h = getHeight();

            int n = atoms.length;
            Point[] pts = new Point[n];
            final double[] depths = new double[n];

            int i;

            // Rotate and project all atoms
            for (i = 0; i < n; i++) {
                double[] r = rotate(atoms[i][0], atoms[i][1], atoms[i][2]);
                pts[i] = project(r[0], r[1], r[2], w, h);
                depths[i] = r[2];
            }

            // Draw bonds (single/double)
            for (i = 0; i < bonds.length; i++) {
                int a = bonds[i][0];
                int b = bonds[i][1];
                int order = bondOrder[i];

                float thickness = (float) Math.max(1.5,
                        5.0 - (depths[a] + depths[b]) / 250.0);
                g2.setStroke(new BasicStroke(thickness,
                        BasicStroke.CAP_ROUND,
                        BasicStroke.JOIN_ROUND));
                g2.setColor(Color.DARK_GRAY);

                int x1 = pts[a].x;
                int y1 = pts[a].y;
                int x2 = pts[b].x;
                int y2 = pts[b].y;

                g2.drawLine(x1, y1, x2, y2);

                // Draw parallel line for double bonds (P=O)
                if (order == 2) {
                    int dx = y2 - y1;
                    int dy = x1 - x2;
                    double len = Math.sqrt(dx * dx + dy * dy);
                    if (len > 0) {
                        int ox = (int) (dx / len * 6);
                        int oy = (int) (dy / len * 6);
                        g2.drawLine(x1 + ox, y1 + oy, x2 + ox, y2 + oy);
                    }
                }
            }

            // Depth-sort atoms (farther first)
            Integer[] order = new Integer[n];
            for (i = 0; i < n; i++) {
                order[i] = new Integer(i);
            }

            java.util.Arrays.sort(order, new java.util.Comparator<Integer>() {
                public int compare(Integer a, Integer b) {
                    double da = depths[a.intValue()];
                    double db = depths[b.intValue()];
                    if (da < db) return 1;
                    if (da > db) return -1;
                    return 0;
                }
            });

            // Draw atoms
            for (i = 0; i < n; i++) {
                int idx = order[i].intValue();
                drawAtom(g2, pts[idx].x, pts[idx].y, depths[idx], labels[idx]);
            }

            // Legend
            g2.setColor(Color.BLACK);
            g2.setFont(new Font("SansSerif", Font.PLAIN, 12));

            String title = "Diammonium hydrogen phosphate, (NH4)2HPO4";
            String note1 = "Central PO4: one P=O, one P–OH, and two P–O–(NH4+) linkages.";
            String note2 = "N atoms are NH4+ (four N–H each); all valences are satisfied (P=5, N=3+1, O=2, H=1 in Lewis sense).";

            g2.drawString(title, 12, 18);
            drawWrappedString(g2, note1, 12, 36, 760);
            drawWrappedString(g2, note2, 12, 54, 760);
        }

        /**
         * Simple word-wrapped text drawing.
         */
        private void drawWrappedString(Graphics2D g2, String text, int x, int y, int maxWidth) {
            FontMetrics fm = g2.getFontMetrics();
            String[] words = text.split(" ");
            String line = "";
            int curY = y;
            int dy = fm.getHeight();
            int i;

            for (i = 0; i < words.length; i++) {
                String test = (line.length() == 0) ? words[i] : (line + " " + words[i]);
                if (fm.stringWidth(test) > maxWidth && line.length() > 0) {
                    g2.drawString(line, x, curY);
                    curY += dy;
                    line = words[i];
                } else {
                    line = test;
                }
            }
            if (line.length() > 0) {
                g2.drawString(line, x, curY);
            }
        }

        /**
         * Draw a shaded atom sphere with an element label.
         */
        private void drawAtom(Graphics2D g2, int cx, int cy, double depth, String element) {
            int radius;
            Color fill;
            Color outline;

            if ("P".equals(element)) {
                radius = 15;
                fill = new Color(255, 180, 0);      // orange-ish
                outline = new Color(180, 110, 0);
            } else if ("O".equals(element)) {
                radius = 13;
                fill = new Color(240, 160, 160);    // red-ish
                outline = new Color(140, 40, 40);
            } else if ("N".equals(element)) {
                radius = 13;
                fill = new Color(160, 160, 240);    // bluish
                outline = new Color(40, 40, 140);
            } else if ("H".equals(element)) {
                radius = 8;
                fill = new Color(240, 240, 240);    // white
                outline = new Color(150, 150, 150);
            } else {
                radius = 10;
                fill = Color.LIGHT_GRAY;
                outline = Color.DARK_GRAY;
            }

            // Depth-based shading
            double clamped = depth;
            if (clamped < -600.0) clamped = -600.0;
            if (clamped > 600.0)  clamped = 600.0;
            double shade = 1.0 - clamped / 1800.0;
            if (shade < 0.6) shade = 0.6;
            if (shade > 1.2) shade = 1.2;
            fill = multiplyColor(fill, shade);

            int d = radius * 2;
            Ellipse2D.Double circle = new Ellipse2D.Double(cx - radius, cy - radius, d, d);

            g2.setColor(fill);
            g2.fill(circle);

            g2.setColor(outline);
            g2.setStroke(new BasicStroke(2.0f));
            g2.draw(circle);

            // Element symbol
            g2.setColor(Color.BLACK);
            g2.setFont(new Font("SansSerif", Font.BOLD, 11));
            FontMetrics fm = g2.getFontMetrics();
            int sw = fm.stringWidth(element);
            int textX = cx - sw / 2;
            int textY = cy + fm.getAscent() / 2 - 2;
            g2.drawString(element, textX, textY);
        }

        /**
         * Simple color scaling for shading.
         */
        private Color multiplyColor(Color c, double k) {
            int r = (int) (c.getRed() * k);
            int g = (int) (c.getGreen() * k);
            int b = (int) (c.getBlue() * k);

            if (r < 0)   r = 0;
            if (r > 255) r = 255;
            if (g < 0)   g = 0;
            if (g > 255) g = 255;
            if (b < 0)   b = 0;
            if (b > 255) b = 255;

            return new Color(r, g, b);
        }
    }
}