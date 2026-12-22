import React from 'react';
import { createPortal } from 'react-dom';
import { AnimatePresence, motion } from 'motion/react';

interface DeleteConfirmDialogProps {
  isOpen: boolean;
  isDeleting?: boolean;
  title?: string;
  description?: string;
  onCancel: () => void;
  onConfirm: () => void;
}

export function DeleteConfirmDialog({
  isOpen,
  isDeleting = false,
  title = 'Delete entry?',
  description = 'This will permanently delete this entry. This action cannot be undone.',
  onCancel,
  onConfirm,
}: DeleteConfirmDialogProps) {
  if (typeof document === 'undefined') return null;

  return createPortal(
    <AnimatePresence>
      {isOpen && (
        <div className="fixed inset-0 z-[70] flex items-center justify-center p-4">
          <motion.div
            initial={{ opacity: 0 }}
            animate={{ opacity: 1 }}
            exit={{ opacity: 0 }}
            transition={{ duration: 0.15 }}
            onClick={() => !isDeleting && onCancel()}
            className="absolute inset-0 bg-black/45 backdrop-blur-xs cursor-pointer"
          />
          <motion.div
            initial={{ scale: 0.92, opacity: 0, y: 12 }}
            animate={{ scale: 1, opacity: 1, y: 0 }}
            exit={{ scale: 0.92, opacity: 0, y: 10 }}
            transition={{ type: 'spring', stiffness: 400, damping: 28 }}
            onClick={(e) => e.stopPropagation()}
            className="relative bg-md-sys-color-surface w-full max-w-sm rounded-[28px] shadow-xl p-6 flex flex-col gap-3.5 border border-md-sys-color-surface-variant/40 z-10"
          >
            <h3 className="text-xl font-bold text-md-sys-color-on-surface">{title}</h3>
            <p className="text-sm text-md-sys-color-on-surface-variant leading-relaxed">
              {description}
            </p>
            <div className="flex justify-end gap-2 mt-3">
              <button
                type="button"
                onClick={onCancel}
                disabled={isDeleting}
                className="px-5 py-2.5 rounded-full text-sm font-semibold text-md-sys-color-on-surface hover:bg-md-sys-color-surface-variant/50 transition-all active:scale-95 cursor-pointer disabled:opacity-50"
              >
                Cancel
              </button>
              <button
                type="button"
                onClick={onConfirm}
                disabled={isDeleting}
                className="px-5 py-2.5 rounded-full text-sm font-semibold bg-md-sys-color-error text-md-sys-color-on-error hover:opacity-90 transition-all active:scale-95 cursor-pointer disabled:opacity-50"
              >
                {isDeleting ? 'Deleting...' : 'Delete'}
              </button>
            </div>
          </motion.div>
        </div>
      )}
    </AnimatePresence>,
    document.body
  );
}
