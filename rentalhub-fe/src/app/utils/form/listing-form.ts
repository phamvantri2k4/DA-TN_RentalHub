export interface ListingFormValue {
  title: string;
  description: string;
}

export function emptyListingForm(): ListingFormValue {
  return {
    title: '',
    description: ''
  };
}

/** Client-side validation for the create listing form, aligned with the backend constraints. */
export function validateListingForm(form: ListingFormValue): Record<string, string> {
  const errors: Record<string, string> = {};
  const title = form.title.trim();
  const description = form.description.trim();

  if (!title) errors['title'] = 'Vui lòng nhập tiêu đề tin đăng';
  else if (title.length > 200) errors['title'] = 'Tiêu đề tin đăng tối đa 200 ký tự';

  if (!description) errors['description'] = 'Vui lòng nhập mô tả tin đăng';
  else if (description.length > 2000) errors['description'] = 'Mô tả tin đăng tối đa 2000 ký tự';

  return errors;
}
