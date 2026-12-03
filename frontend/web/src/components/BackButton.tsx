import { ArrowLeft } from 'lucide-react';
import { useNavigate } from 'react-router';
import { Button } from '@/components/ui/button';
import { useCanGoBack } from '@/shell/app-history';

/**
 * The ← at the top left of every customer screen but Início. By default it goes back in the
 * history or, when the app has no history yet (the first address opened), to Início. A screen
 * with steps passes its own `onBack`.
 */
export function BackButton({
  label = 'Voltar',
  onBack,
  disabled = false,
}: {
  label?: string;
  onBack?: () => void;
  disabled?: boolean;
}) {
  const navigate = useNavigate();
  const canGoBack = useCanGoBack();
  const back = () => {
    if (onBack) onBack();
    // Nothing of the app's own to go back to (first address, even after a redirect): Início.
    else if (canGoBack()) void navigate(-1);
    else void navigate('/inicio');
  };
  return (
    <Button
      type="button"
      variant="ghost"
      size="icon"
      aria-label={label}
      disabled={disabled}
      onClick={back}
      className="-ml-2 size-11 self-start rounded-full"
    >
      <ArrowLeft aria-hidden="true" className="size-5" />
    </Button>
  );
}
