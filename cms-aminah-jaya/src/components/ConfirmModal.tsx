import { Show, createSignal } from "solid-js";
import Modal from "./Modal";
import { AlertTriangle, Loader2 } from "lucide-solid";

interface ConfirmModalProps {
  isOpen: boolean;
  onClose: () => void;
  onConfirm: () => Promise<void> | void;
  title: string;
  message: string;
  confirmText?: string;
  cancelText?: string;
  isDanger?: boolean;
}

export default function ConfirmModal(props: ConfirmModalProps) {
  const [isLoading, setIsLoading] = createSignal(false);

  const handleConfirm = async () => {
    setIsLoading(true);
    try {
      await props.onConfirm();
      props.onClose();
    } catch (error) {
      console.error("Confirmation action failed:", error);
    } finally {
      setIsLoading(false);
    }
  };

  return (
    <Modal
      isOpen={props.isOpen}
      onClose={props.onClose}
      title={props.title}
      maxWidth="max-w-md"
    >
      <div class="confirm-body">
        <div class="confirm-message">
          <span class={`confirm-icon ${props.isDanger ? "is-danger" : ""}`}>
            <AlertTriangle size={22} />
          </span>
          <p>{props.message}</p>
        </div>

        <div class="confirm-actions">
          <button class="btn btn-secondary" onClick={props.onClose} disabled={isLoading()}>
            {props.cancelText || "Cancel"}
          </button>
          <button
            class={`btn ${props.isDanger ? "btn-danger" : "btn-primary"}`}
            onClick={handleConfirm}
            disabled={isLoading()}
          >
            <Show when={isLoading()}>
              <Loader2 class="animate-spin" />
            </Show>
            {isLoading() ? "Processing..." : (props.confirmText || "Confirm")}
          </button>
        </div>
      </div>
    </Modal>
  );
}
