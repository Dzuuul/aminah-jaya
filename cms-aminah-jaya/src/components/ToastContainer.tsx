import { For } from "solid-js";
import { Portal } from "solid-js/web";
import { CheckCircle, AlertCircle, Info, AlertTriangle, X } from "lucide-solid";
import { toasts, toast } from "../lib/toast";

const icons = {
  success: CheckCircle,
  error: AlertCircle,
  info: Info,
  warning: AlertTriangle,
};

export default function ToastContainer() {
  return (
    <Portal>
      <div class="toast-stack" role="status" aria-live="polite">
        <For each={toasts()}>
          {(t) => {
            const Icon = icons[t.type];
            return (
              <div class={`toast toast--${t.type}`}>
                <Icon />
                <div class="toast-message">{t.message}</div>
                <button class="toast-close" onClick={() => toast.dismiss(t.id)} aria-label="Tutup">
                  <X size={16} />
                </button>
              </div>
            );
          }}
        </For>
      </div>
    </Portal>
  );
}
