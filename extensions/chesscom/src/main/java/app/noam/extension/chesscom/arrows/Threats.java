package app.noam.extension.chesscom.arrows;

import android.view.ViewGroup;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import app.noam.extension.chesscom.Utils;
import app.noam.extension.chesscom.board.Board;
import app.noam.extension.chesscom.board.BoardViews;

/**
 * After a move, the legal squares of the piece that moved, from its new square, captures
 * included. Legal means the move does not leave the mover's own king attacked, so pinned pieces
 * show fewer squares. Castling and promotion are not generated, and en passant captures are not
 * offered as threats.
 */
public final class Threats {
    private static final int[][] KNIGHT = {{1, 2}, {2, 1}, {2, -1}, {1, -2}, {-1, -2}, {-2, -1}, {-2, 1}, {-1, 2}};
    private static final int[][] KING = {{1, 0}, {1, 1}, {0, 1}, {-1, 1}, {-1, 0}, {-1, -1}, {0, -1}, {1, -1}};
    private static final int[][] ORTHOGONAL = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};
    private static final int[][] DIAGONAL = {{1, 1}, {1, -1}, {-1, 1}, {-1, -1}};

    /** Green: the moved piece can be captured. Blue: one of your pieces hangs. */
    static final int GREEN = 0xCC3CB043, BLUE = 0xCC1E88E5;

    private Threats() {}

    /**
     * Called when a move starts; empty sets clear the previous highlights. Your side is the one at
     * the bottom of the board. Threats show the mover's legal squares; the mover's piece is green
     * when one of your pieces can take it, and each of your pieces that hangs is blue.
     */
    public static void show(ViewGroup pieceView, Board.Move move) {
        Set<Integer> targets = new LinkedHashSet<>();
        Map<Integer, Integer> tints = new LinkedHashMap<>();
        try {
            if (move != null && Arrows.threatsEnabled()) {
                Object board = BoardViews.host(pieceView);
                char[] position = Board.position(BoardViews.position(board));
                if (position != null) {
                    char[] next = after(position, move);
                    targets = legalTargets(next, move.to);
                    boolean you = !BoardViews.flip(board);
                    if (move.white() != you && canTake(next, move.to, you)) tints.put(move.to, GREEN);
                    for (int square = 0; square < 64; square++) {
                        if (hangs(next, square, you)) tints.put(square, BLUE);
                    }
                }
            }
        } catch (Throwable throwable) {
            Utils.logError("Threats failed", throwable);
        }
        Arrows.showThreats(pieceView, targets, tints);
    }

    /** Whether one of the given colour's pieces has a legal move to {@code square}. */
    static boolean canTake(char[] position, int square, boolean white) {
        for (int from = 0; from < 64; from++) {
            char piece = position[from];
            if (piece == 0 || Character.isUpperCase(piece) != white) continue;
            if (legalTargets(position, from).contains(square)) return true;
        }
        return false;
    }

    /**
     * A piece of the given colour hangs when an enemy can legally capture it and either no piece of
     * its colour can legally recapture, or the cheapest enemy capturer is worth less than it. Kings
     * never hang.
     */
    static boolean hangs(char[] position, int square, boolean white) {
        char piece = position[square];
        if (piece == 0 || Character.isUpperCase(piece) != white || Character.toLowerCase(piece) == 'k') return false;
        List<Integer> enemies = legalAttackers(position, square, !white);
        if (enemies.isEmpty()) return false;
        if (legalAttackers(position, square, white).isEmpty()) return true;
        int cheapest = Integer.MAX_VALUE;
        for (int from : enemies) cheapest = Math.min(cheapest, value(position[from]));
        return cheapest < value(piece);
    }

    /**
     * The pieces of one colour that could legally capture on {@code square}: each one's capture is
     * played out, and it counts only if its own king is then safe, so pinned pieces are left out.
     */
    static List<Integer> legalAttackers(char[] position, int square, boolean byWhite) {
        List<Integer> out = new ArrayList<>();
        for (int from : Board.attackers(position, square, byWhite)) {
            char[] next = position.clone();
            next[square] = next[from];
            next[from] = 0;
            int king = kingAt(next, byWhite);
            if (king < 0 || !Board.attacked(next, king, !byWhite)) out.add(from);
        }
        return out;
    }

    private static int value(char piece) {
        switch (Character.toLowerCase(piece)) {
            case 'p': return 1;
            case 'n': case 'b': return 3;
            case 'r': return 5;
            case 'q': return 9;
            default: return 0;
        }
    }

    /** The board with the move played, so the mover sits on its target square. Idempotent. */
    static char[] after(char[] position, Board.Move move) {
        char[] next = position.clone();
        if (move.enPassant) next[move.capturedSquare()] = 0;
        next[move.to] = move.piece;
        next[move.from] = 0;
        return next;
    }

    /** Legal destinations of the piece on {@code from}, captures included. */
    static Set<Integer> legalTargets(char[] position, int from) {
        Set<Integer> out = new LinkedHashSet<>();
        char piece = position[from];
        if (piece == 0) return out;
        boolean white = Character.isUpperCase(piece);
        for (int to : targets(position, from, piece)) {
            if (!safe(position, from, to, white)) continue;
            out.add(to);
        }
        return out;
    }

    /** Destinations ignoring whether the mover's king is left in check. */
    private static List<Integer> targets(char[] position, int from, char piece) {
        boolean white = Character.isUpperCase(piece);
        int file = from % 8, rank = from / 8;
        List<Integer> out = new ArrayList<>();
        switch (Character.toLowerCase(piece)) {
            case 'p': {
                int dir = white ? 1 : -1;
                int ahead = rank + dir;
                if (ahead >= 0 && ahead < 8 && position[at(file, ahead)] == 0) {
                    out.add(at(file, ahead));
                    int twice = rank + 2 * dir;
                    if (rank == (white ? 1 : 6) && position[at(file, twice)] == 0) out.add(at(file, twice));
                }
                for (int df = -1; df <= 1; df += 2) {
                    if (inside(file + df, ahead) && enemy(position[at(file + df, ahead)], white)) {
                        out.add(at(file + df, ahead));
                    }
                }
                break;
            }
            case 'n':
            case 'k': {
                int[][] steps = Character.toLowerCase(piece) == 'n' ? KNIGHT : KING;
                for (int[] step : steps) {
                    int f = file + step[0], r = rank + step[1];
                    if (inside(f, r) && usable(position[at(f, r)], white)) out.add(at(f, r));
                }
                break;
            }
            case 'b':
                slide(position, file, rank, white, DIAGONAL, out);
                break;
            case 'r':
                slide(position, file, rank, white, ORTHOGONAL, out);
                break;
            case 'q':
                slide(position, file, rank, white, DIAGONAL, out);
                slide(position, file, rank, white, ORTHOGONAL, out);
                break;
            default:
                break;
        }
        return out;
    }

    private static void slide(char[] position, int file, int rank, boolean white, int[][] dirs, List<Integer> out) {
        for (int[] dir : dirs) {
            int f = file + dir[0], r = rank + dir[1];
            while (inside(f, r)) {
                char occupant = position[at(f, r)];
                if (occupant != 0 && !enemy(occupant, white)) break; // own piece blocks
                out.add(at(f, r));
                if (occupant != 0) break;                            // capture ends the ray
                f += dir[0];
                r += dir[1];
            }
        }
    }

    /** True when the mover's king is not attacked after the move. */
    private static boolean safe(char[] position, int from, int to, boolean white) {
        char[] next = position.clone();
        next[to] = next[from];
        next[from] = 0;
        int king = kingAt(next, white);
        return king < 0 || !Board.attacked(next, king, !white);
    }

    private static int kingAt(char[] position, boolean white) {
        char king = white ? 'K' : 'k';
        for (int square = 0; square < 64; square++) if (position[square] == king) return square;
        return -1;
    }

    private static boolean enemy(char occupant, boolean white) {
        return occupant != 0 && Character.isUpperCase(occupant) != white;
    }

    private static boolean usable(char occupant, boolean white) {
        return occupant == 0 || enemy(occupant, white);
    }

    private static boolean inside(int file, int rank) {
        return file >= 0 && file < 8 && rank >= 0 && rank < 8;
    }

    private static int at(int file, int rank) {
        return file + 8 * rank;
    }
}
